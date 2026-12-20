package war;

import com.fasterxml.jackson.databind.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties={"game.port=0","spring.datasource.url=jdbc:h2:mem:arena","logging.file.name=target/tests.log"})
class ArenaTest {
    @Autowired Arena arena;
    @Autowired TestRestTemplate api;
    @Autowired Accounts db;
    @Test void capture(){
        Room r=new Room("A");r.add("left");r.add("right");r.start();
        var p=r.players.getFirst();p.direction="LEFT";r.move(p);assertEquals(0,p.x);
        p.direction="RIGHT";for(int i=0;i<30;i++)r.move(p);
        assertEquals(28,p.x);
        var q=r.players.getLast();q.direction="DOWN";r.move(q);r.move(p);
        assertEquals(30,p.score);assertEquals(1,q.score);
        for(int i=0;i<1860;i++)r.step();
        assertEquals(10,r.results.getFirst().delta);
        assertEquals(-10,r.results.getLast().delta);
    }
    @Test void shift(){
        Room r=new Room("B");r.add("A");r.add("B");r.start();
        var p=r.players.getFirst();p.direction="DOWN";
        r.boost(p);assertEquals(0,p.boost);
        for(int i=0;i<60;i++)r.step();
        assertEquals(0,p.y);assertEquals(1800,r.ticks);
        r.boost(p);
        for(int i=0;i<20;i++)r.step();
        assertEquals(10,p.y);
        r.boost(p);assertEquals(80,p.boost);
        for(int i=0;i<80;i++)r.step();
        p.direction="UP";assertEquals(0,p.boost);
        for(int i=0;i<20;i++)r.step();
        assertEquals(24,p.y);
        r.boost(p);assertEquals(0,p.boost);
        for(int i=0;i<180;i++)r.step();
        r.boost(p);assertEquals(100,p.boost);
    }
    @Test void bombAndBrush(){
        Room r=new Room("C");r.add("a");r.add("b");
        var a=r.players.getFirst();var b=r.players.getLast();
        a.x=5;a.y=6;b.x=5;b.y=14;
        r.select(b,"BRUSH");r.start();r.activate(a,"BOMB");assertEquals(1,a.score);
        for(int i=0;i<60;i++)r.step();
        r.select(a,"BRUSH");r.activate(a,"BRUSH");assertEquals(0,a.skillWait);
        r.paintAt(b,4,6);
        r.activate(a,"BOMB");assertEquals(25,a.score);assertEquals(1,b.score);
        r.activate(b,"BOMB");assertEquals(0,b.skillWait);
        r.activate(b,"BRUSH");r.boost(b);b.direction="RIGHT";
        for(int i=0;i<26;i++)r.step();
        assertEquals(13+1+24,b.score);assertEquals(0,b.brushSteps);
        r.activate(b,"BRUSH");assertEquals(0,b.brushSteps);
        b.direction="";
        for(int i=26;i<300;i++)r.step();
        r.activate(b,"BRUSH");assertEquals(12,b.brushSteps);
        for(int i=0;i<80;i++)r.step();
        assertEquals(0,b.brushSteps);
    }
    @Test void cornerBomb(){
        Room r=new Room("D");r.add("a");r.add("b");r.start();r.countdown=0;
        var p=r.players.getFirst();r.activate(p,"BOMB");assertEquals(9,p.score);
        p.direction="RIGHT";r.move(p);r.activate(p,"BOMB");assertEquals(9,p.score);
    }
    class Peer implements AutoCloseable {
        Socket s;
        PrintWriter out;
        BufferedReader in;
        Peer(String key)throws Exception{
            s=new Socket("127.0.0.1",arena.port);s.setSoTimeout(3500);
            out=new PrintWriter(s.getOutputStream(),true,StandardCharsets.UTF_8);
            in=new BufferedReader(new InputStreamReader(s.getInputStream(),StandardCharsets.UTF_8));
            out.println(arena.json.writeValueAsString(Map.of("token",key)));
        }
        void cmd(String type,String value)throws Exception{out.println(arena.json.writeValueAsString(Map.of("type",type,"value",value)));}
        JsonNode until(String type)throws Exception{
            for(int n=0;n<150;n++){
                var m=arena.json.readTree(in.readLine());
                if(type.equals(m.path("type").asText()))return m;
            }
            throw new AssertionError(type);
        }
        public void close() throws IOException{s.close();}
    }
    @Test void mixedLevels(){
        int[] totals=new int[3];
        for(int trial=0;trial<30;trial++){
            Room r=new Room("MIX");r.add("Host");
            for(int i=0;i<3;i++){
                r.addBot();var bot=r.players.getLast();
                assertEquals(Bot.Level.MEDIUM,bot.level);
                r.setBotLevel(bot.name,Bot.Level.values()[(trial+i)%3].name());
            }
            r.setBotLevel("Host","HARD");assertNull(r.find("Host").level);
            var first=r.players.get(1);var original=first.level;
            r.setBotLevel(first.name,"INVALID");assertEquals(original,first.level);
            r.start();r.setBotLevel(first.name,"HARD");assertEquals(original,first.level);
            for(int i=0;i<1860;i++)r.step();
            for(var p:r.players)if(p.bot)totals[p.level.ordinal()]+=p.score;
            assertEquals(4,r.results.size());
        }
        System.out.println("Bot scores over 30 simulations: "+Arrays.toString(totals));
    }
    @Test void lobbyLevels()throws Exception{
        String a=api.postForObject("/auth/register",new Credentials("Captain","sample42"),JsonNode.class).get("token").asText();
        String b=api.postForObject("/auth/register",new Credentials("Second","sample42"),JsonNode.class).get("token").asText();
        try(Peer host=new Peer(a);Peer guest=new Peer(b)){
            host.until("LOBBY");guest.until("LOBBY");
            host.cmd("CREATE","");
            String code=host.until("WAIT").get("room").asText();
            guest.cmd("JOIN",code);guest.until("WAIT");
            host.cmd("RULE","size:40");host.cmd("RULE","duration:60");
            host.cmd("RULE","closure:true");
            host.cmd("ADD_BOT","");host.cmd("ADD_BOT","");
            host.cmd("BOT_SKILL","Бот Рик:BRUSH");
            host.cmd("BOT_SKILL","Бот Пикс:BOMB");
            host.cmd("BOT_LEVEL","Бот Рик:EASY");
            host.cmd("BOT_LEVEL","Бот Пикс:HARD");
            for(Peer peer:List.of(host,guest)){
                JsonNode list=null;
                for(int j=0;j<12;j++){
                    list=peer.until("WAIT").get("players");
                    if("HARD".equals(list.path(3).path("level").asText()))break;
                }
                assertEquals("EASY",list.get(2).get("level").asText());
                assertEquals("BRUSH",list.get(2).get("skill").asText());
                assertEquals("BOMB",list.get(3).get("skill").asText());
                assertEquals("HARD",list.get(3).get("level").asText());
            }
            guest.cmd("RULE","size:20");
            guest.cmd("BOT_SKILL","Бот Рик:BOMB");
            guest.cmd("BOT_LEVEL","Бот Рик:HARD");guest.cmd("PING","");guest.until("PONG");
            var packet=guest.until("WAIT");
            assertEquals(40,packet.path("modes").path("size").asInt());
            assertEquals(1600,packet.get("field").size());
            assertEquals(60,packet.get("modes").get("duration").asInt());
            assertTrue(packet.path("modes").path("closure").asBoolean());
            var unchanged=packet.get("players").get(2);
            assertEquals("EASY",unchanged.get("level").asText());
            assertEquals("BRUSH",unchanged.get("skill").asText());
            guest.cmd("LEAVE","");guest.until("LOBBY");host.cmd("LEAVE","");host.until("LOBBY");
        }
    }
    @Test void botAbilitySelection(){
        Room r=new Room("A");r.add("Owner");r.addBot();r.addBot();
        var bot=r.players.get(1);
        r.setBotSkill("Owner","BRUSH");
        r.setBotSkill(bot.name,"BRUSH");
        r.setBotSkill(bot.name,"INVALID");
        r.setBotSkill(r.players.get(2).name,"BOMB");
        assertEquals("BOMB",r.players.getFirst().skill);
        assertEquals("BOMB",r.players.get(2).skill);
        r.start();
        r.setBotSkill(bot.name,"BOMB");
        assertEquals("BRUSH",bot.skill);
        for(int i=0;i<200 && bot.brushSteps==0;i++)r.step();
        assertTrue(bot.brushSteps>0);
    }
    @Test void botMatches(){
        for(int count=1;count<=3;count++){
            Room r=new Room("TEST");r.add("Host");
            for(int i=0;i<count;i++)r.addBot();
            assertEquals(count+1,r.players.size());
            if(count==3){r.addBot();assertEquals(4,r.players.size());}
            r.start();
            for(int i=0;i<1860;i++){
                r.step();
                for(var p:r.players)assertTrue(p.x>=0&&p.x<30&&p.y>=0&&p.y<30);
            }
            assertEquals(count+1,r.results.size());
            for(var row:r.results)assertEquals(0,row.delta);
            for(var p:r.players)assertEquals(p.score,Arrays.stream(r.field).filter(c->c==p.id).count());
            assertTrue(r.players.stream().filter(p->p.bot).mapToInt(p->p.score).sum()>100);
        }
        Room r=new Room("PASS");r.add("Owner");r.addBot();r.add("Guest");
        r.players.removeFirst();r.prune();assertEquals("Guest",r.players.getFirst().name);
        r.players.removeFirst();r.prune();assertTrue(r.players.isEmpty());
    }
    @Test void botRoomOverTcp()throws Exception{
        String key=api.postForObject("/auth/register",new Credentials("Practice","sample42"),JsonNode.class).get("token").asText();
        try(Peer p=new Peer(key)){
            p.until("LOBBY");p.cmd("CREATE","");
            String code=p.until("WAIT").path("room").asText();
            p.cmd("ADD_BOT","");
            var state=p.until("WAIT");
            assertTrue(state.path("practice").asBoolean());
            String bot=state.get("players").get(1).get("name").asText();
            p.cmd("REMOVE_BOT",bot);assertFalse(p.until("WAIT").path("practice").asBoolean());
            p.cmd("ADD_BOT","");p.cmd("START","");
            p.until("PLAY");
            boolean moved=false;
            for(int n=0;n<15 && !moved;n++)moved=p.until("PLAY").get("players").get(1).get("score").asInt()>1;
            assertTrue(moved);
            arena.loop.submit(()->{arena.rooms.get(code).ticks=2;}).sync();
            assertTrue(p.until("END").get("practice").asBoolean());
            arena.writer.submit(()->{}).get();
            assertTrue(db.recent("Practice").isEmpty());assertEquals(1000,db.get("Practice").rating);
        }
    }
    @Test void networkTeams()throws Exception{
        String hostKey=api.postForObject("/auth/register",new Credentials("RedHost","abcdef"),JsonNode.class).get("token").asText();
        String guestKey=api.postForObject("/auth/register",new Credentials("BlueGuest","abcdef"),JsonNode.class).get("token").asText();
        try(Peer h=new Peer(hostKey);Peer g=new Peer(guestKey)){
            h.until("LOBBY");g.until("LOBBY");h.cmd("CREATE","");
            String code=h.until("WAIT").get("room").asText();
            g.cmd("JOIN",code);g.until("WAIT");
            h.cmd("RULE","teams:true");h.cmd("ADD_BOT","");h.cmd("ADD_BOT","");
            for(int i=0;i<10;i++)if(g.until("WAIT").get("players").size()==4)break;
            g.cmd("TEAM","BlueGuest:1");g.cmd("TEAM","Бот Рик:2");
            g.cmd("PING","");g.until("PONG");
            var data=g.until("WAIT").get("players");
            assertEquals(1,data.get(1).get("team").asInt());assertEquals(1,data.get(2).get("team").asInt());
            h.cmd("TEAM","Бот Рик:2");h.cmd("START","");
            assertEquals(2,g.until("PLAY").get("teamScores").size());
            arena.loop.submit(()->{arena.rooms.get(code).ticks=2;}).sync();
            assertEquals(4,h.until("END").get("results").size());
        }
    }
    @Test void rematchWithBots(){
        Room r=new Room("REPLAY");r.add("Owner");r.addBot();r.addBot();r.addBot();
        for(String option:List.of("size:40","duration:120","portals:true","closure:true","quake:true","rush:true","teams:true"))
            r.modes.configure(option);
        r.chooseTeam("Owner","Бот Рик","1");r.chooseTeam("Owner","Бот Пикс","2");
        r.setBotSkill("Бот Рик","BRUSH");r.setBotLevel("Бот Рик","HARD");
        r.select(r.find("Owner"),"BRUSH");
        r.start();r.countdown=0;r.ticks=1;
        r.boost(r.find("Owner"));r.modes.scatter();r.find("Owner").bonus=9;
        r.step();
        r.rematchVotes.add("Owner");
        Room n=r.rematch();
        assertEquals(2400,n.ticks);assertEquals(60,n.countdown);assertEquals(1600,n.field.length);
        assertEquals(4,n.modes.gates.length);assertTrue(n.modes.closure&&n.modes.rush&&n.modes.quake&&n.modes.teams);
        assertTrue(n.modes.gold.isEmpty());assertTrue(n.results.isEmpty());
        assertEquals(1,n.find("Бот Рик").team);assertEquals(Bot.Level.HARD,n.find("Бот Рик").level);
        for(var p:n.players){
            assertEquals(r.find(p.name).id,p.id);assertEquals(r.find(p.name).skill,p.skill);
            assertEquals(1,p.points());assertEquals(0,p.recharge);assertEquals(0,p.skillWait);
        }
    }
    @Test void rematchNetwork()throws Exception{
        String a=api.postForObject("/auth/register",new Credentials("AgainA","abcdef"),JsonNode.class).get("token").asText();
        String b=api.postForObject("/auth/register",new Credentials("AgainB","abcdef"),JsonNode.class).get("token").asText();
        try(Peer h=new Peer(a);Peer g=new Peer(b)){
            h.until("LOBBY");g.until("LOBBY");h.cmd("CREATE","");
            String code=h.until("WAIT").get("room").asText();
            g.cmd("JOIN",code);g.until("WAIT");h.cmd("RULE","size:20");h.cmd("START","");
            h.until("PLAY");
            arena.loop.submit(()->{arena.rooms.get(code).ticks=2;}).sync();
            String first=h.until("END").get("results").get(0).get("matchId").asText();
            g.until("END");h.until("REMATCH_STATUS");g.until("REMATCH_STATUS");
            h.cmd("REMATCH",first);h.cmd("REMATCH",first);
            assertEquals(1,h.until("REMATCH_STATUS").get("ready").asInt());
            assertEquals(1,g.until("REMATCH_STATUS").get("ready").asInt());
            g.cmd("REMATCH",first);
            JsonNode restart=h.until("READY");assertEquals(code,restart.get("room").asText());
            assertEquals(400,restart.get("field").size());g.until("PLAY");
            arena.loop.submit(()->{arena.rooms.get(code).ticks=2;}).sync();
            String second=g.until("END").get("results").get(0).get("matchId").asText();
            assertNotEquals(first,second);h.until("END");
            h.cmd("REMATCH",second);g.cmd("LEAVE",second);
            h.until("REMATCH_CLOSED");g.until("LOBBY");
            h.cmd("RETURN_ROOM",second);
            var waiting=h.until("WAIT");
            assertEquals(code,waiting.get("room").asText());
            assertEquals(1,waiting.get("players").size());
            h.cmd("LEAVE","");h.until("LOBBY");
            arena.writer.submit(()->{}).get();
            assertEquals(2,db.recent("AgainA").size());assertEquals(2,db.get("AgainB").games);
        }
    }
    @Test void returnRoomNetwork()throws Exception{
        String a=api.postForObject("/auth/register",new Credentials("ReturnA","abcdef"),JsonNode.class).get("token").asText();
        String b=api.postForObject("/auth/register",new Credentials("ReturnB","abcdef"),JsonNode.class).get("token").asText();
        try(Peer h=new Peer(a);Peer g=new Peer(b)){
            h.until("LOBBY");g.until("LOBBY");h.cmd("CREATE","");
            String code=h.until("WAIT").get("room").asText();
            g.cmd("JOIN",code);g.until("WAIT");
            h.cmd("RULE","teams:true");h.cmd("ADD_BOT","");h.cmd("ADD_BOT","");
            h.cmd("BOT_LEVEL","Бот Рик:HARD");h.cmd("START","");
            h.until("PLAY");
            arena.loop.submit(()->{arena.rooms.get(code).ticks=2;}).sync();
            String id=g.until("END").get("results").get(0).get("matchId").asText();
            h.until("END");h.cmd("REMATCH",id);h.cmd("PING","");h.until("PONG");
            g.cmd("RETURN_ROOM",id);
            assertEquals(code,h.until("WAIT").get("room").asText());
            var wait=g.until("WAIT");
            assertTrue(wait.get("modes").get("teams").asBoolean());
            assertEquals(4,wait.get("players").size());
            assertEquals("HARD",wait.get("players").get(2).get("level").asText());
            h.cmd("RULE","size:40");h.cmd("RULE","teams:false");
            h.cmd("REMOVE_BOT","Бот Рик");h.cmd("START","");
            var next=g.until("READY");
            assertEquals(1600,next.get("field").size());
            assertEquals(3,next.get("players").size());
            arena.loop.submit(()->{Room r=arena.rooms.get(code);r.countdown=0;r.ticks=2;}).sync();
            h.until("END");g.until("END");
        }
    }
    @Test void network()throws Exception{
        try(Peer bad=new Peer("bad")){bad.until("DENIED");}
        List<Peer> peers=new ArrayList<>();
        List<String> keys=new ArrayList<>();
        try{
            for(int i=0;i<50;i++){
                var c=new Credentials("test"+i,"abcdef");
                var response=api.postForObject("/auth/register",c,JsonNode.class);
                keys.add(response.get("token").asText());
            }
            for(String key:keys)peers.add(new Peer(key));
            for(var p:peers)p.until("LOBBY");
            for(int i=0;i<50;i+=2)peers.get(i).cmd("CREATE","");
            for(int i=0;i<50;i+=2)peers.get(i+1).cmd("JOIN",peers.get(i).until("WAIT").get("room").asText());
            for(int i=1;i<50;i+=2)peers.get(i).until("WAIT");
            for(int i=0;i<50;i+=2)peers.get(i).cmd("START","");
            for(var p:peers)p.until("PLAY");
            long start=System.nanoTime();
            for(var p:peers)p.cmd("MOVE","DOWN");
            for(var p:peers)while(p.until("PLAY").get("players").get(0).get("y").asInt()==0){}
            long elapsed=(System.nanoTime()-start)/1000000;
            System.out.println("50 peers move visible (ms): "+elapsed);
            assertTrue(elapsed<=200);
            peers.getFirst().cmd("BOMB","");
            boolean used=false;
            for(int i=0;i<20 && !used;i++)used=peers.getFirst().until("PLAY").get("players").get(0).path("skillWait").asInt()>0;
            assertTrue(used);
            peers.getFirst().cmd("BOOST","");
            boolean boosted=false;
            for(int i=0;i<20 && !boosted;i++)boosted=peers.getFirst().until("PLAY").get("players").get(0).get("boost").asInt()>0;
            assertTrue(boosted);
            peers.getFirst().close();
            peers.set(0,new Peer(keys.getFirst()));
            assertTrue(peers.getFirst().until("PLAY").get("players").get(0).get("y").asInt()>0);
            arena.loop.submit(()->arena.rooms.values().stream().filter(r->r.ticks>0).forEach(r->r.ticks=2)).sync();
            for(var p:peers)p.until("END");
            for(int i=0;i<50 && db.get("test49").games==0;i++)Thread.sleep(100);
            assertEquals(1,db.recent("test49").size());
        }finally{for(var p:peers)p.close();}
    }
}


















