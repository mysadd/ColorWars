package war;

import com.fasterxml.jackson.databind.*;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.*;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import io.netty.handler.codec.*;
import io.netty.handler.codec.string.*;
import io.netty.handler.timeout.ReadTimeoutHandler;
import jakarta.annotation.PreDestroy;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import org.slf4j.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.*;
import org.springframework.stereotype.Component;

@Component
class Arena implements ApplicationRunner {
    final Logger log=LoggerFactory.getLogger(Arena.class);
    final ObjectMapper json=new ObjectMapper();
    final Accounts db;
    final NioEventLoopGroup loop=new NioEventLoopGroup(1);
    final Map<String,Channel> sockets=new HashMap<>();
    final Map<String,Room> rooms=new LinkedHashMap<>();
    final ExecutorService writer=Executors.newSingleThreadExecutor();
    @Value("${game.port}") int port;
    Arena(Accounts db){this.db=db;}
    public void run(ApplicationArguments args) throws Exception {
        Channel server=new ServerBootstrap().group(loop).channel(NioServerSocketChannel.class)
            .childOption(ChannelOption.TCP_NODELAY,true)
            .childHandler(new ChannelInitializer<Channel>(){
                protected void initChannel(Channel c){
                    c.pipeline().addLast(new ReadTimeoutHandler(15),new LineBasedFrameDecoder(1024),
                        new StringDecoder(StandardCharsets.UTF_8),new StringEncoder(StandardCharsets.UTF_8),new Client());
                }
            }).bind(port).sync().channel();
        port=((java.net.InetSocketAddress)server.localAddress()).getPort();
        log.info("Arena TCP {}",port);
        loop.scheduleAtFixedRate(()->{
            try{tick();}catch(Exception e){log.error("tick",e);}
        },0,50,TimeUnit.MILLISECONDS);
    }
    @PreDestroy void stop(){loop.shutdownGracefully();writer.shutdown();}
    Room room(String name){
        for(Room r:rooms.values())if(!r.departed.contains(name) && r.find(name)!=null)return r;
        return null;
    }
    void send(Channel c,Object data){
        try{if(c!=null && c.isWritable())c.writeAndFlush(json.writeValueAsString(data)+"\n");}
        catch(Exception e){log.warn("send",e);}
    }
    int count;
    void rematchStatus(Room r){
        if(!r.departed.isEmpty()){
            closed(r,r.departed.iterator().next());
            return;
        }
        int humans=0;
        List<String> missing=new ArrayList<>();
        for(Room.Pawn p:r.players)if(!p.bot){
            humans++;
            if(!p.online || !r.rematchVotes.contains(p.name))missing.add(p.name);
        }
        for(Room.Pawn p:r.players)if(!p.bot && p.online)
            send(sockets.get(p.name),Map.of("type","REMATCH_STATUS","match",r.finishedId(),
                "total",humans,"ready",humans-missing.size(),"missing",missing,"voted",r.rematchVotes.contains(p.name)));
    }
    void closed(Room r,String name){
        for(Room.Pawn p:r.players)if(!p.bot && p.online && !r.departed.contains(p.name))
            send(sockets.get(p.name),Map.of("type","REMATCH_CLOSED","match",r.finishedId(),"left",name));
    }
    void tick(){
        count++;
        for(Iterator<Room> it=rooms.values().iterator();it.hasNext();){
            Room r=it.next();
            if(r.ticks==0){
                for(Room.Pawn p:r.players)
                    if(!p.bot && !p.online && System.currentTimeMillis()-p.offlineSince>15000)r.depart(p.name);
                if(!r.hasHumans())it.remove();
                else if(count%20==0)rematchStatus(r);
                continue;
            }
            r.prune();
            if(r.players.isEmpty()){it.remove();continue;}
            if(r.step()){
                log.info("Finished {} {}",r.code,r.results.getFirst().matchId);
                if(!r.practice())writer.execute(()->{
                    try{db.finish(r.results);}
                    catch(Exception e){log.error("Result storage",e);}
                });
            }
            if(r.ticks>=0 || count%4==0)
                for(Room.Pawn p:r.players)if(!p.bot)send(sockets.get(p.name),r.state());
            if(r.ticks==0)rematchStatus(r);
        }
        if(count%10==0)for(var entry:sockets.entrySet())if(room(entry.getKey())==null)lobby(entry.getValue());
    }
    void lobby(Channel c){
        send(c,Map.of("type","LOBBY","rooms",rooms.values().stream().filter(r->r.ticks<0 && !r.players.isEmpty() && r.players.size()<4)
            .map(r->Map.of("code",r.code,"modes",r.modes,"practice",r.practice(),"host",r.players.getFirst().name,"size",r.players.size())).toList()));
    }
    class Client extends SimpleChannelInboundHandler<String>{
        String name;
        protected void channelRead0(ChannelHandlerContext ctx,String line)throws Exception{
            Channel c=ctx.channel();
            JsonNode m=json.readTree(line);
            String type=m.path("type").asText();
            if(name==null){
                try{name=db.verify(m.path("token").asText());}
                catch(Exception ex){reject(c);return;}
                Channel old=sockets.put(name,c);
                if(old!=null && old!=c)reject(old);
                log.info("Connected {}",name);
                Room r=room(name);
                if(r==null)lobby(c);
                else {Room.Pawn p=r.find(name);p.online=true;p.direction="";send(c,r.state());}
                return;
            }
            if(sockets.get(name)!=c)return;
            if(type.equals("PING")){
                send(c,Map.of("type","PONG","sent",m.path("sent").asLong()));
                return;
            }
            Room r=room(name);
            if(r==null){
                if(type.equals("CREATE")){
                    String code;
                    do{code=UUID.randomUUID().toString().substring(0,5).toUpperCase(Locale.ROOT);}while(rooms.containsKey(code));
                    r=new Room(code);rooms.put(code,r);r.add(name);
                }else if(type.equals("JOIN")){
                    r=rooms.get(m.path("value").asText());
                    if(r!=null && r.ticks<0 && !r.players.isEmpty() && r.players.size()<4)r.add(name);
                    else send(c,Map.of("type","ERROR","message","Комната уже недоступна"));
                }
                if(r!=null && r.find(name)!=null)r.select(r.find(name),m.path("skill").asText());
            }else if(r.ticks==0){
                if(!r.finishedId().equals(m.path("value").asText()))return;
                if(type.equals("LEAVE")){
                    r.depart(name);
                    if(r.hasHumans())closed(r,name);else rooms.remove(r.code);
                    lobby(c);return;
                }
                if(type.equals("RETURN_ROOM")){
                    Room waiting=r.waitingRoom();
                    rooms.put(r.code,waiting);
                    for(Room.Pawn p:waiting.players)if(!p.bot && p.online)send(sockets.get(p.name),waiting.state());
                    log.info("Reopened {} after {}",r.code,r.finishedId());
                    return;
                }
                if(type.equals("REMATCH") && r.departed.isEmpty()){
                    r.rematchVotes.add(name);
                    if(r.readyForRematch()){
                        rooms.put(r.code,r.rematch());
                        log.info("Rematch {} after {}",r.code,r.finishedId());
                    }else rematchStatus(r);
                }
            }else if(r.ticks<0){
                if(type.equals("TEAM")){
                    String[] pick=m.path("value").asText().split(":",2);
                    if(pick.length==2)r.chooseTeam(name,pick[0],pick[1]);
                }
                if(type.equals("SELECT"))r.select(r.find(name),m.path("value").asText());
                if(type.equals("LEAVE")){r.players.remove(r.find(name));r.prune();lobby(c);return;}
                if(r.players.getFirst().name.equals(name)){
                    if(type.equals("RULE"))r.modes.configure(m.path("value").asText());
                    if(type.equals("BOT_LEVEL") || type.equals("BOT_SKILL")){
                        String[] selection=m.path("value").asText().split(":",2);
                        if(selection.length==2){
                            if(type.equals("BOT_SKILL"))r.setBotSkill(selection[0],selection[1]);
                            else r.setBotLevel(selection[0],selection[1]);
                        }
                    }
                    if(type.equals("ADD_BOT"))r.addBot();
                    if(type.equals("REMOVE_BOT"))r.removeBot(m.path("value").asText());
                }
                if(type.equals("START") && r.players.getFirst().name.equals(name)){
                    r.start();if(r.ticks>0)log.info("Start {} players {}",r.code,r.players.size());
                }
            }else if(type.equals("BOOST"))r.boost(r.find(name));
            else if(type.equals("BOMB") || type.equals("BRUSH"))r.activate(r.find(name),type);
            else if(type.equals("MOVE")){
                String dir=m.path("value").asText();
                r.find(name).direction=switch(dir){
                    case "UP","DOWN","LEFT","RIGHT"->dir;
                    default->"";
                };
            }
        }
        void reject(Channel c){c.writeAndFlush("{\"type\":\"DENIED\"}\n").addListener(ChannelFutureListener.CLOSE);}
        public void channelInactive(ChannelHandlerContext ctx){
            if(name!=null && sockets.remove(name,ctx.channel())){
                Room r=room(name);
                if(r!=null){
                    Room.Pawn p=r.find(name); p.online=false;r.rematchVotes.remove(name);p.direction="";p.offlineSince=System.currentTimeMillis();
                }
                log.info("Disconnected {}",name);
            }
        }
        public void exceptionCaught(ChannelHandlerContext ctx,Throwable ex){ctx.close();}
    }
}


















