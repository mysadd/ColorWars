package war;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TeamsTest {
    @Test void selection(){
        Room r=new Room("A");r.add("Host");r.addBot();r.add("Guest");
        r.modes.configure("teams:true");r.start();assertEquals(-1,r.ticks);
        r.addBot();assertTrue(r.balanced());
        r.chooseTeam("Guest","Бот Рик","2");
        r.chooseTeam("Host","Guest","1");
        assertTrue(r.balanced());
        r.chooseTeam("Guest","Guest","1");r.start();assertEquals(-1,r.ticks);
        r.chooseTeam("Host","Бот Рик","2");r.start();assertEquals(1800,r.ticks);
        r.chooseTeam("Guest","Guest","2");assertEquals(1,r.find("Guest").team);
        for(int i=0;i<1860;i++)r.step();
        for(var result:r.results)assertEquals(0,result.delta);
    }
    @Test void sharedLoop(){
        Room r=new Room("B");for(String name:new String[]{"A","B","C","D"})r.add(name);
        r.teams(true);r.modes.closure=true;r.start();r.countdown=0;
        var a=r.find("A");var b=r.find("B");var c=r.find("C");
        assertEquals(a.x,c.x);assertNotEquals(a.y,c.y);
        r.paintAt(b,3,3);
        for(int i=2;i<=5;i++){
            r.paintAt(c,2,i);r.paintAt(c,i,2);r.paintAt(a,5,i);
            if(i!=3)r.paintAt(a,i,5);
        }
        int score=c.score;r.paintAt(a,2,2);assertEquals(score,c.score);
        a.x=4;a.y=5;a.direction="LEFT";r.move(a);
        assertEquals(1,b.score);assertEquals(18,r.teamScore(1));assertEquals(2,r.teamScore(2));
        c.bonus=3;assertEquals(21,r.teamScore(1));
        r.ticks=1;r.step();
        for(var result:r.results){
            boolean won=r.find(result.player).team==1;
            assertEquals(won?10:-10,result.delta);assertEquals(won?1:2,result.place);
        }
    }
    @Test void quakeDecay(){
        assertEquals(1,MatchView.tremor(0));assertEquals(.25,MatchView.tremor(180000000));
        assertEquals(0,MatchView.tremor(360000000));
    }
}
