package war;

import com.fasterxml.jackson.databind.*;
import javafx.application.*;
import javafx.geometry.*;
import javafx.scene.*;
import javafx.scene.canvas.*;
import javafx.scene.control.*;
import javafx.scene.input.*;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import java.io.*;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

public class Game extends Application {
    static final String[] colors={"#efe9d8","#ff5461","#459eff","#4bcb79","#ffca30"};
    final ObjectMapper json=new ObjectMapper();
    final HttpClient http=HttpClient.newBuilder().connectTimeout(java.time.Duration.ofSeconds(4)).build();
    final BorderPane root=new BorderPane();
    final Label status=label("","muted");
    final TextField host=new TextField("localhost"),name=new TextField();
    final PasswordField pass=new PasswordField();
    String server,user,token="",screen="",last="",direction="";
    volatile int generation;
    volatile PrintWriter out;
    final Menus menus=new Menus(this);
    MatchView match;
    boolean shift;
    String skill="BOMB";
    final Set<KeyCode> pressedSkills=new HashSet<>();
    long ping=-1;
    final LinkedHashMap<KeyCode,String> held=new LinkedHashMap<>();
    JsonNode cached;
    Label label(String s,String style){
        Label l=new Label(s);l.getStyleClass().add(style);return l;
    }
    Button button(String s,Runnable action){
        Button b=new Button(s);b.setOnAction(e->action.run());return b;
    }
    Button primary(String s,Runnable action){
        Button b=button(s,action);b.getStyleClass().add("primary");return b;
    }
    VBox card(Node... nodes){
        VBox v=new VBox(13,nodes);v.getStyleClass().add("card");v.setMaxSize(Region.USE_PREF_SIZE,Region.USE_PREF_SIZE);return v;
    }
    HBox line(Node... nodes){
        HBox box=new HBox(16,nodes);box.setAlignment(Pos.CENTER_LEFT);return box;
    }
    void show(String id,Node... nodes){
        root.setTop(Ink.wordmark());root.setPadding(new Insets(10,22,10,22));
        screen=id;last="";status.setText("");
        HBox h=line(nodes);h.setAlignment(Pos.CENTER);root.setCenter(h);
    }
    public void start(Stage stage){
        root.setPadding(new Insets(18,28,18,28));
        root.setTop(Ink.wordmark());
        var params=new SnapshotParameters();params.setFill(Color.TRANSPARENT);
        stage.getIcons().add(MatchView.logo(64).snapshot(params,null));
        root.setBottom(status);
        status.managedProperty().bind(status.textProperty().isNotEmpty());
        Scene scene=new Scene(root,1020,710);
        scene.getStylesheets().add(getClass().getResource("/ui.css").toExternalForm());
        scene.setOnKeyPressed(e->{
            if(!screen.equals("PLAY"))return;
            if(e.getCode()==KeyCode.X){
                if(pressedSkills.add(KeyCode.X))send(skill,"");
                return;
            }
            if(e.getCode()==KeyCode.SHIFT){
                if(!shift){shift=true;send("BOOST","");}
                return;
            }
            String next=switch(e.getCode()){
                case W,UP->"UP"; case S,DOWN->"DOWN"; case A,LEFT->"LEFT"; case D,RIGHT->"RIGHT"; default->"";
            };
            if(!next.isEmpty() && held.putIfAbsent(e.getCode(),next)==null) steer(next);
        });
        scene.setOnKeyReleased(e->{
            pressedSkills.remove(e.getCode());
            if(e.getCode()==KeyCode.SHIFT)shift=false;
            if(held.remove(e.getCode())!=null)steer(held.isEmpty()?"":held.lastEntry().getValue());
        });
        stage.focusedProperty().addListener((o,a,b)->{if(!b)halt();});
        stage.setTitle("Color Wars");stage.setScene(scene);stage.setMinWidth(955);stage.setMinHeight(690);
        login(false);
        if(Boolean.getBoolean("war.check")){
            root.applyCss();root.layout();
            if(getParameters().getRaw().contains("check")){
                user="Ruslan";
                Room demo=new Room("A1937");
                for(String who:List.of(user,"Anna","Mira","Саша"))demo.add(who);
                demo.start();demo.countdown=0;
                for(int y=0;y<30;y++)for(int x=0;x<30;x++){
                    int d=Math.min(x,29-x)+Math.min(y,29-y);
                    if(d<12+(x*7+y*5)%3)demo.paintAt(demo.players.get((x<15?0:1)+(y<15?0:2)),x,y);
                }
                demo.ticks=1240;
                demo.find(user).y=5;demo.find("Anna").x=22;demo.find("Anna").y=6;
                demo.find("Mira").x=6;demo.find("Mira").y=22;
                demo.find("Саша").x=18;demo.find("Саша").y=24;
                demo.boost(demo.find(user));ping=24;
                demo.find(user).direction="RIGHT";
                for(int i=0;i<20;i++)demo.step();
                receive(json.valueToTree(demo.state()));
                root.applyCss();root.layout();match.draw(System.nanoTime());
                var image=root.snapshot(null,null);
                var pixels=new java.awt.image.BufferedImage((int)image.getWidth(),(int)image.getHeight(),2);
                for(int y=0;y<pixels.getHeight();y++)for(int x=0;x<pixels.getWidth();x++)
                    pixels.setRGB(x,y,image.getPixelReader().getArgb(x,y));
                try{javax.imageio.ImageIO.write(pixels,"png",new File("target/preview.png"));}catch(IOException e){throw new UncheckedIOException(e);}
                System.out.println("JavaFX OK "+image.getWidth());
                demo.find(user).skill="BRUSH";demo.activate(demo.find(user),"BRUSH");
                demo.find(user).boost=0;demo.ticks=160;
                receive(json.valueToTree(demo.state()));
                match.setManaged(false);
                for(int width:new int[]{884,1320}){
                    match.resize(width,width==884?550:780);match.layout();match.draw(System.nanoTime());
                    var shotOptions=new SnapshotParameters();shotOptions.setFill(Color.web("#0b1020"));
                    var pic=match.snapshot(shotOptions,null);
                    if(pic.getWidth()!=width)throw new IllegalStateException("Check width "+pic.getWidth());
                    var testImage=new java.awt.image.BufferedImage(width,(int)pic.getHeight(),2);
                    for(int y=0;y<testImage.getHeight();y++)for(int x=0;x<width;x++)
                        testImage.setRGB(x,y,pic.getPixelReader().getArgb(x,y));
                    try{javax.imageio.ImageIO.write(testImage,"png",new File("target/arena"+width+".png"));}catch(IOException e){throw new UncheckedIOException(e);}
                }
                match.setManaged(true);
                VisualCheck.run(this,scene);
                for(int count:new int[]{2,4}){
                    var data=json.createObjectNode();
                    var scores=data.putArray("results");
                    var players=data.putArray("players");
                    String[] names={"hizzo","mysadd","МногобуквенноеИмя","Anna"};
                    user=names[1];
                    for(int i=0;i<count;i++){
                        players.addObject().put("name",names[i]).put("id",i+1);
                        scores.addObject().put("place",i+1).put("player",names[i])
                            .put("points",new int[]{260,107,89,43}[i]).put("delta",(count-1-2*i)*10);
                    }
                    end(data);root.applyCss();root.layout();
                    var shot=root.snapshot(null,null);
                    for(int y=0;y<pixels.getHeight();y++)for(int x=0;x<pixels.getWidth();x++)
                        pixels.setRGB(x,y,shot.getPixelReader().getArgb(x,y));
                    try{javax.imageio.ImageIO.write(pixels,"png",new File("target/results"+count+".png"));}catch(IOException e){throw new UncheckedIOException(e);}
                }
                var leaders=json.createArrayNode();
                var account=json.createObjectNode();
                var history=account.putArray("history");
                String[] demoNames={"hizzo","Mira","mysadd","Ruslan","СеверныйВетер","Anna","Alex"};
                for(int i=0;i<50;i++)leaders.addObject().put("name",i<7?demoNames[i]:"Player"+i)
                    .put("rating",1420-i*10).put("games",87-i).put("wins",50-i);
                account.set("profile",leaders.get(2));
                for(int i=0;i<20;i++)history.addObject().put("room","C"+(4261-i*23)).put("played",System.currentTimeMillis()-i*6720000L)
                    .put("points",new int[]{268,197,109,254,68}[i%5]).put("place",new int[]{1,2,3,1,4}[i%5]).put("delta",new int[]{20,0,-10,30,-30}[i%5]);
                for(String id:List.of("leaders","history","empty","last")){
                    if(id.equals("empty")){
                        history.removeAll();account.putObject("profile").put("games",0).put("wins",0).put("rating",1000);
                    }
                    boolean profile=id.equals("history")||id.equals("empty");
                    var view=new PlayerTables(this,profile?account:leaders,profile);
                    if(id.equals("last"))view.page(view.pages-1);
                    show("INFO",view.card);root.applyCss();root.layout();
                    var shot=root.snapshot(null,null);
                    for(int y=0;y<pixels.getHeight();y++)for(int x=0;x<pixels.getWidth();x++)
                        pixels.setRGB(x,y,shot.getPixelReader().getArgb(x,y));
                    try{javax.imageio.ImageIO.write(pixels,"png",new File("target/"+id+".png"));}catch(IOException e){throw new UncheckedIOException(e);}
                }
                user="mysadd";
                var packet=json.createObjectNode();
                var rooms=packet.putArray("rooms");
                cached=packet;
                for(String id:List.of("empty-lobby","lobby","waiting","bots","guest","login","register")){
                    if(id.equals("empty-lobby"))lobby();
                    if(id.equals("lobby")){
                        for(int i=0;i<8;i++)rooms.addObject().put("code","A"+(1937+i*113))
                            .put("host",leaders.get(i+3).path("name").asText()).put("size",1+i%3);
                        lobby();
                    }
                    if(id.equals("waiting")||id.equals("bots")||id.equals("guest")){
                        Room room=new Room("A1937");
                        room.add("mysadd");room.add("СеверныйВетер");room.addBot();
                        room.find("СеверныйВетер").skill="BRUSH";
                        if(id.equals("guest")){room.add("Alex");user="Alex";}
                        if(id.equals("bots")){
                            room.players.remove(room.find("СеверныйВетер"));room.addBot();room.addBot();
                            room.setBotLevel("Бот Рик","EASY");room.setBotLevel("Бот Блиц","HARD");
                        }
                        if(!id.equals("waiting")){
                            for(String option:List.of("teams:true","size:40","duration:120","portals:true","closure:true","rush:true","quake:true"))
                                room.modes.configure(option);
                        }
                        menus.waiting(json.valueToTree(room.state()));
                    }
                    if(id.equals("login")||id.equals("register"))login(id.equals("register"));
                    root.applyCss();root.layout();
                    var shot=root.snapshot(null,null);
                    for(int y=0;y<pixels.getHeight();y++)for(int x=0;x<pixels.getWidth();x++)
                        pixels.setRGB(x,y,shot.getPixelReader().getArgb(x,y));
                    try{javax.imageio.ImageIO.write(pixels,"png",new File("target/"+id+".png"));}catch(IOException e){throw new UncheckedIOException(e);}
                }
                Platform.exit();return;
            }
        }
        stage.show();
    }
    void steer(String next){
        if(!next.equals(direction)){direction=next;send("MOVE",next.isEmpty()?"STOP":next);}
    }
    void halt(){held.clear();pressedSkills.clear();shift=false;steer("");}
    void login(boolean register){
        generation++;out=null;pass.clear();
        cached=null;ping=-1;
        menus.login(register);
    }
    JsonNode request(String path,Object body)throws Exception{
        var b=HttpRequest.newBuilder(URI.create("http://"+server+":8090"+path)).timeout(java.time.Duration.ofSeconds(8));
        if(body!=null)b.header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)));
        else b.header("Authorization","Bearer "+token);
        var res=http.send(b.build(),HttpResponse.BodyHandlers.ofString());
        if(res.statusCode()!=200)throw new IOException(switch(res.statusCode()){
            case 401->"Проверьте имя и пароль";case 409->"Это имя занято";default->"Проверьте длину пароля и имя (буквы, цифры, _)";});
        return json.readTree(res.body());
    }
    void auth(boolean reg){
        server=host.getText().trim();user=name.getText().trim();String pw=pass.getText();
        if(!server.matches("[a-zA-Z0-9.-]+")){status.setText("Введите IP или имя сервера");return;}
        int id=++generation;status.setText("Подключение…");
        Thread.startVirtualThread(()->{
            try{
                String key=request(reg?"/auth/register":"/auth/login",Map.of("name",user,"password",pw)).get("token").asText();
                Platform.runLater(()->{if(id==generation){
                    token=key;pass.clear();screen="CONNECT";root.setCenter(label("Подключение к арене…","title"));
                    Thread.startVirtualThread(()->connect(id,key));
                }});
            }catch(Exception e){Platform.runLater(()->{if(id==generation)status.setText(e.getMessage()==null?"Сервер недоступен. Проверьте адрес.":e.getMessage());});}
        });
    }
    void connect(int id,String key){
        while(id==generation){
            try(Socket s=new Socket()){
                s.connect(new InetSocketAddress(server,9090),3000);s.setSoTimeout(4000);s.setTcpNoDelay(true);
                var in=new BufferedReader(new InputStreamReader(s.getInputStream(),StandardCharsets.UTF_8));
                var writer=new PrintWriter(s.getOutputStream(),true,StandardCharsets.UTF_8);
                if(id!=generation)return;
                writer.println(json.writeValueAsString(Map.of("token",key)));out=writer;
                long ping=0;
                while(id==generation){
                    JsonNode m=json.readTree(in.readLine());
                    if(System.currentTimeMillis()-ping>2000){writer.println("{\"type\":\"PING\",\"sent\":"+System.nanoTime()+"}");ping=System.currentTimeMillis();}
                    Platform.runLater(()->{if(id==generation)receive(m);});
                    if(m.path("type").asText().equals("DENIED"))return;
                }
            }catch(Exception ex){
                Platform.runLater(()->{if(id==generation){halt();status.setText("Связь потеряна. Повторное подключение…");}});
                try{Thread.sleep(1200);}catch(InterruptedException e){return;}
            }
        }
    }
    void send(String type,String value){
        try{if(out!=null)out.println(json.writeValueAsString(Map.of("type",type,"value",value,"skill",skill)));}catch(Exception ignored){}
    }
    String finishedMatch="";
    Button again,returnRoom;
    Label voteInfo;
    VBox rematchControls(){
        again=primary("Реванш",()->{
            again.setDisable(true);
            send("REMATCH",finishedMatch);
        });
        voteInfo=label("Тот же состав и настройки матча","muted");
        Button back=button("Вернуться в лобби",()->{
            send("LEAVE",finishedMatch);
            finishedMatch="";
            lobby();
        });
        returnRoom=button("Вернуться в комнату",()->send("RETURN_ROOM",finishedMatch));
        returnRoom.setTooltip(new Tooltip("Вернуть оставшихся участников к настройкам без запуска матча"));
        for(Button b:List.of(back,returnRoom,again)){
            b.setMaxWidth(Double.MAX_VALUE);
            b.setPrefWidth(204);HBox.setHgrow(b,Priority.ALWAYS);
        }
        return new VBox(10,voteInfo,line(back,returnRoom,again));
    }
    void closeRematch(String reason){
        again.setDisable(true);again.setText("Реванш недоступен");
        voteInfo.setText(reason);
    }
    void receive(JsonNode m){
        String t=m.path("type").asText();
        if(status.getText().startsWith("Связь"))status.setText("");
        switch(t){
            case "DENIED"->{login(false);status.setText("Сессия завершена или открыт другой клиент");}
            case "ERROR"->status.setText(m.path("message").asText());
            case "REMATCH_STATUS"->{
                if(screen.equals("END") && finishedMatch.equals(m.path("match").asText())){
                    boolean voted=m.get("voted").asBoolean();
                    int total=m.get("total").asInt(),ready=m.get("ready").asInt();
                    again.setDisable(voted);
                    again.setText(voted?"Готовы  "+ready+" / "+total:"Реванш");
                    StringJoiner names=new StringJoiner(", ");
                    for(var n:m.path("missing"))names.add(n.asText());
                    voteInfo.setText(total==1?"Боты готовы. Настройки сохранятся.":voted?"Ждём остальных игроков — "+names:
                        "За реванш "+ready+" из "+total+"  •  Состав и настройки сохранятся");
                }
            }
            case "REMATCH_CLOSED"->{
                if(screen.equals("END") && finishedMatch.equals(m.path("match").asText())){
                    closeRematch(m.path("left").asText()+" вышел из матча. Можно вернуться в комнату.");
                }
            }
            case "LOBBY"->{cached=m;
                if(screen.equals("END")&&!finishedMatch.isEmpty()){
                    finishedMatch="";returnRoom.setDisable(true);closeRematch("Комната закрыта. Можно вернуться в лобби.");
                }
                if(!screen.equals("INFO")&&!screen.equals("END"))lobby();}
            case "WAIT"->{finishedMatch="";menus.waiting(m);}
            case "READY","PLAY"->play(m);
            case "PONG"->ping=Math.max(0,(System.nanoTime()-m.path("sent").asLong())/1000000);
            case "END"->end(m);
        }
    }
    void lobby(){menus.lobby();}
    void play(JsonNode m){
        if(!screen.equals("PLAY")){
            halt();screen="PLAY";status.setText("");
            root.setTop(null);root.setPadding(Insets.EMPTY);match=new MatchView(this);root.setCenter(match);
        }
        for(var p:m.get("players"))if(user.equals(p.path("name").asText()))skill=p.path("skill").asText("BOMB");
        match.update(m);
    }
    void end(JsonNode m){
        finishedMatch=m.path("results").path(0).path("matchId").asText();
        halt();
        boolean winner=false;
        for(var r:m.get("results"))if(r.get("place").asInt()==1 && user.equals(r.get("player").asText()))winner=true;
        VBox v=Standings.build(this,m,winner);
        show("END",v);
        var pop=new javafx.animation.ScaleTransition(javafx.util.Duration.millis(360),v);
        pop.setFromX(.8);pop.setFromY(.8);pop.setToX(1);pop.setToY(1);pop.play();
        if(winner){
            Canvas rain=new Canvas(800,560);rain.setMouseTransparent(true);
            var layer=new StackPane(v,rain);root.setCenter(layer);
            new javafx.animation.AnimationTimer(){
                long start;
                public void handle(long now){
                    if(start==0)start=now;
                    double t=(now-start)/1e9;
                    var g=rain.getGraphicsContext2D();g.clearRect(0,0,800,560);
                    if(t>3 || rain.getScene()==null){stop();return;}
                    for(int i=0;i<104;i++){
                        g.setFill(MatchView.ink[i%4+1]);
                        g.fillRoundRect(i*97%800+15*Math.sin(i+4*t),t*(255+i%7*29)-i*41%200,7,11,3,3);
                    }
                }
            }.start();
        }
    }
    void info(boolean me){
        VBox loading=card(label("Загрузка…","muted"),button("Вернуться в лобби",this::lobby));
        show("INFO",loading);
        Node pending=root.getCenter();
        Thread.startVirtualThread(()->{
            try{
                JsonNode data=request(me?"/users/me":"/leaderboard",null);
                Platform.runLater(()->{
                    if(root.getCenter()==pending)show("INFO",new PlayerTables(this,data,me).card);
                });
            }catch(Exception e){
                Platform.runLater(()->{
                    if(root.getCenter()==pending)loading.getChildren().set(0,label("Не удалось загрузить данные. Проверьте соединение.","muted"));
                });
            }
        });
    }
    public void stop(){generation++;}
}
























