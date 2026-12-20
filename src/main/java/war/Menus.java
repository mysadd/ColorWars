package war;

import com.fasterxml.jackson.databind.JsonNode;
import javafx.geometry.*;
import javafx.scene.canvas.Canvas;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import java.util.List;
import static war.Standings.*;
import static war.PlayerTables.spacer;

final class Menus {
    private static final String LIGHT="#fff8e6", MINT="#ffcf38", SOFT="#bdb9ae", DARK="#30302c";
    private final Game game;
    private final VBox rooms=new VBox(8);
    private int page;
    Menus(Game game){this.game=game;}

    private Button wide(Button b){
        b.setMaxWidth(Double.MAX_VALUE);HBox.setHgrow(b,Priority.ALWAYS);
        return b;
    }
    private Label heading(String s,int w,boolean left){
        return tile(s,w,23,12,left,SOFT,"transparent");
    }
    private HBox rules(){
        return new HBox(6,tile("2–4 игрока",120,38,14,false,MINT,DARK),
            tile("30–180 с",120,38,14,false,LIGHT,DARK),tile("20–40 клеток",120,38,14,false,LIGHT,DARK));
    }
    void login(boolean register){
        game.name.setPromptText("Имя игрока");game.pass.setPromptText("Пароль");
        Button go=wide(game.primary(register?"Создать аккаунт":"Войти",()->game.auth(register)));
        go.setDefaultButton(true);
        VBox form=new VBox(10,game.label(register?"Регистрация":"Вход в игру","title"),
            game.label("Сервер","muted"),game.host,game.name,game.pass,
            game.label("Имя 3–16 символов  /  Пароль 6–24","muted"),go,
            wide(game.button(register?"Уже есть аккаунт":"Регистрация",()->game.login(!register))));
        form.setPrefWidth(318);
        Canvas art=new Canvas(372,206);
        var pen=art.getGraphicsContext2D();
        pen.setFill(Ink.paper);pen.fillRect(0,0,372,206);
        for(int i=0;i<4;i++){
            pen.save();pen.translate(i%2==0?0:372,i<2?0:206);
            pen.scale(i%2==0?1:-1,i<2?1:-1);
            pen.setFill(MatchView.ink[i+1]);
            for(int j=0;j<5;j++)pen.fillRect(0,j*23,23*(8-j+(i+j)%2),23);
            pen.restore();
            Ink.face(pen,i+1,i%2==0?76:296,i<2?57:148,76,i%2==0?1:-1,i<2?1:-1,0);
        }
        VBox intro=new VBox(12,art,game.label("Захвати больше клеток","title"),rules());
        intro.setAlignment(Pos.CENTER_LEFT);
        HBox panel=game.line(intro,form);panel.setSpacing(34);
        game.show("LOGIN",game.card(panel));
    }
    private VBox abilities(boolean waiting){
        var bomb=wide(game.button("Бомба",()->{}));
        var brush=wide(game.button("Кисть",()->{}));
        Label hint=game.label("","muted");
        for(Button pick:List.of(bomb,brush)){
            Canvas symbol=new Canvas(22,22);
            pick.setGraphic(symbol);
        }
        Runnable refresh=()->{
            boolean b=game.skill.equals("BOMB");
            bomb.getStyleClass().remove("primary");brush.getStyleClass().remove("primary");
            (b?bomb:brush).getStyleClass().add("primary");
            for(Button pick:List.of(bomb,brush)){
                var pen=((Canvas)pick.getGraphic()).getGraphicsContext2D();
                pen.clearRect(0,0,22,22);
                Ink.icon(pen,pick==bomb?"BOMB":"BRUSH",11,11,21,(pick==bomb)==b?Ink.black:Ink.paper);
            }
            hint.setText(b?"Квадрат 5 × 5 вокруг игрока":"3 клетки в ширину • 12 шагов за 4 с");
        };
        for(Button pick:List.of(bomb,brush))pick.setOnAction(e->{
            game.skill=pick==bomb?"BOMB":"BRUSH";refresh.run();
            if(waiting)game.send("SELECT",game.skill);
        });
        refresh.run();
        HBox buttons=game.line(bomb,brush);buttons.setSpacing(6);
        return new VBox(8,game.label("X   /   СПОСОБНОСТЬ","muted"),buttons,hint,
            game.label("15 с перезарядки  •  Shift — разгон","muted"));
    }
    void lobby(){
        if(!game.screen.equals("LOBBY")){
            VBox menu=new VBox(10,tile(game.user,258,46,18,true,MINT,DARK),
                wide(game.button("Мой профиль",()->game.info(true))),
                wide(game.button("Рейтинг игроков",()->game.info(false))),
                abilities(false),wide(game.button("Выйти из аккаунта",()->game.login(false))));
            menu.setPrefWidth(258);
            rooms.setPrefWidth(532);
            var layout=game.line(menu,rooms);layout.setSpacing(26);layout.setAlignment(Pos.TOP_LEFT);
            var header=game.line(game.label("Лобби","title"),spacer(),rules());
            game.show("LOBBY",game.card(header,layout));
        }
        String key=String.valueOf(game.cached);
        if(!key.equals(game.last)){game.last=key;renderRooms();}
    }
    void renderRooms(){
        var list=game.cached==null?game.json.createArrayNode():game.cached.path("rooms");
        int pages=Math.max(1,(list.size()+4)/5);
        page=Math.min(page,pages-1);
        rooms.getChildren().setAll(game.line(game.label("Открытые комнаты","logo"),spacer(),
            game.primary("Создать комнату",()->game.send("CREATE",""))));
        if(list.isEmpty()){
            VBox empty=new VBox(9,MatchView.logo(46),game.label("Пока нет открытых комнат","logo"),
                game.label("Создайте комнату, чтобы друзья могли войти.","muted"));
            empty.setAlignment(Pos.CENTER);empty.setMinHeight(290);
            empty.setStyle("-fx-background-color:#252522;-fx-background-radius:12;");
            rooms.getChildren().add(empty);return;
        }
        GridPane grid=new GridPane();grid.setHgap(0);grid.setVgap(4);
        grid.addRow(0,heading("КОД",88,false),heading("ВЛАДЕЛЕЦ",234,true),heading("ИГРОКИ",90,false));
        for(int i=page*5;i<Math.min(list.size(),page*5+5);i++){
            var room=list.get(i);String code=room.path("code").asText();
            String fill=i%2==0?DARK:"#252522";
            var join=game.button("Войти",()->game.send("JOIN",code));join.setPrefWidth(108);
            var options=room.path("modes");
            int side=options.path("size").asInt(30);
            join.setTooltip(new Tooltip((options.path("teams").asBoolean()?"2 × 2 • ":"")+options.path("duration").asInt(90)+" с • "+side+" × "+side+
                (options.path("portals").asBoolean()?" • Порталы":"")+(options.path("closure").asBoolean()?" • Замыкание":"")+
                (options.path("quake").asBoolean()?" • Землетрясение":"")+(options.path("rush").asBoolean()?" • Золотая лихорадка":"")));
            grid.addRow(i%5+1,tile(code,88,43,15,false,MINT,fill),
                tile((options.path("teams").asBoolean()?"2×2  ":"")+room.path("host").asText()+(room.path("practice").asBoolean()?"  ·  с ботами":""),234,43,15,true,LIGHT,fill),
                tile(room.path("size").asText()+" / 4",90,43,15,false,LIGHT,fill),join);
        }
        grid.setMinHeight(259);rooms.getChildren().add(grid);
        if(pages>1){
            var prev=game.button("Назад",()->{page--;renderRooms();});
            var next=game.button("Далее",()->{page++;renderRooms();});
            prev.setDisable(page==0);next.setDisable(page==pages-1);
            rooms.getChildren().add(game.line(prev,game.label((page+1)+" / "+pages,"muted"),next));
        }
    }
    private MenuButton botMenu(String caption,String setting,String who,int width){
        MenuButton menu=new MenuButton(caption);
        menu.setPrefSize(width,44);
        menu.setAccessibleText(setting+": "+who);
        menu.getStyleClass().add("bot-level");
        return menu;
    }
    private javafx.scene.Node abilityCell(JsonNode player,boolean host,String fill){
        if(player.isMissingNode())return tile("—",134,44,14,false,SOFT,fill);
        String who=player.path("name").asText();
        String current=player.path("skill").asText("BOMB").equals("BOMB")?"Бомба":"Кисть";
        if(!host || !player.path("bot").asBoolean())return tile(current,134,44,14,false,LIGHT,fill);
        MenuButton menu=botMenu(current,"Способность",who,134);
        for(String choice:List.of("BOMB","BRUSH")){
            MenuItem item=new MenuItem(choice.equals("BOMB")?"Бомба":"Кисть");
            item.setOnAction(e->game.send("BOT_SKILL",who+":"+choice));
            menu.getItems().add(item);
        }
        return menu;
    }
    javafx.scene.Node difficulty(JsonNode player,boolean host,String fill){
        if(!player.path("bot").asBoolean())return tile("—",142,44,14,false,SOFT,fill);
        String who=player.path("name").asText();
        Bot.Level current=Bot.Level.valueOf(player.path("level").asText("MEDIUM"));
        if(!host)return tile(current.label,142,44,14,false,LIGHT,fill);
        MenuButton menu=botMenu(current.label,"Сложность",who,142);
        for(Bot.Level level:Bot.Level.values()){
            MenuItem item=new MenuItem(level.label);
            item.setOnAction(e->game.send("BOT_LEVEL",who+":"+level.name()));
            menu.getItems().add(item);
        }
        return menu;
    }
    private javafx.scene.Node choice(JsonNode mode,boolean host,String key,int... choices){
        boolean size=key.equals("size");
        int current=mode.path(key).asInt(size?30:90);
        String title=size?current+" × "+current:current+" с";
        if(!host)return tile(title,104,38,14,false,LIGHT,DARK);
        MenuButton menu=botMenu(title,size?"Поле":"Время","матч",104);
        for(int n:choices){
            var item=new MenuItem(size?n+" × "+n:n+" с");
            item.setOnAction(e->game.send("RULE",key+":"+n));
            menu.getItems().add(item);
        }
        return menu;
    }
    private VBox settings(JsonNode m,boolean host){
        HBox row=new HBox(5,choice(m,host,"duration",30,60,90,120,180),choice(m,host,"size",20,30,40));
        row.setAlignment(Pos.CENTER_LEFT);
        String[] keys={"portals","closure","quake","rush"};
        String[] names={"Порталы","Замыкание","Землетрясение","Золотая лихорадка"};
        String[] descriptions={"Вход переносит к парному знаку. Занятый выход блокирует перенос.",
            "Замкните контур своего цвета, чтобы забрать клетки внутри.",
            "Случайно освобождает около 15 % территории каждого игрока.",
            "За 8 секунд соберите золотые ромбы. Каждый даёт 3 очка."};
        for(int i=0;i<keys.length;i++){
            String key=keys[i];boolean enabled=m.path(key).asBoolean();
            Button b=game.button((enabled?"✓ ":"+ ")+names[i],()->game.send("RULE",key+":"+!enabled));
            if(enabled)b.getStyleClass().add("primary");
            b.setStyle("-fx-padding:10 7;-fx-font-size:13px;");
            b.setPrefWidth(new int[]{102,117,149,184}[i]);
            b.setTooltip(new Tooltip(descriptions[i]));
            if(!host){b.setMouseTransparent(true);b.setFocusTraversable(false);}
            row.getChildren().add(b);
        }
        return new VBox(4,game.label(host?"Время, поле и режимы  •  Нажмите, чтобы включить или выключить":"Настройки владельца комнаты","muted"),row);
    }
    private javafx.scene.Node teamChoice(JsonNode p,boolean editable,String fill){
        int team=p.path("team").asInt();
        if(team==0)return tile("—",124,44,14,false,SOFT,fill);
        String text=team==1?"Красные":"Синие";
        if(!editable)return tile(text,124,44,14,false,Game.colors[team],fill);
        String name=p.path("name").asText();
        MenuButton pick=botMenu(text,"Команда",name,124);
        for(int i=1;i<=2;i++){
            int side=i;
            MenuItem item=new MenuItem(i==1?"Красные":"Синие");
            item.setOnAction(e->game.send("TEAM",name+":"+side));
            pick.getItems().add(item);
        }
        return pick;
    }
    void waiting(JsonNode state){
        if(game.screen.equals("WAIT") && game.last.equals(state.toString()))return;
        var list=state.path("players");
        boolean host=game.user.equals(list.get(0).path("name").asText());
        boolean online=true;
        boolean teams=state.path("modes").path("teams").asBoolean();
        int red=0,blue=0;
        int nameWidth=teams?222:276,roleWidth=teams?90:108;
        GridPane grid=new GridPane();grid.setHgap(0);grid.setVgap(2);
        grid.addRow(0,heading("ИГРОК",nameWidth,true),heading("РОЛЬ",roleWidth,false),
            heading("СЛОЖНОСТЬ",142,false),heading("СПОСОБНОСТЬ",134,false),heading("СТАТУС",138,false));
        if(teams)grid.add(heading("КОМАНДА",124,false),5,0);
        for(int i=0;i<4;i++){
            var p=list.path(i);boolean vacant=p.isMissingNode();
            boolean mine=game.user.equals(p.path("name").asText());
            String fill=mine?"#49412b":i%2==0?DARK:"#252522";
            String skill=p.path("skill").asText("BOMB");
            if(mine)game.skill=skill;
            Label name=tile(vacant?"Свободное место":p.path("name").asText(),nameWidth,44,15,true,vacant?SOFT:LIGHT,fill);
            if(!vacant){
                int color=p.path(teams?"team":"id").asInt();
                if(color==1)red++;else if(color==2)blue++;
                name.setGraphic(new Circle(6,MatchView.ink[color]));name.setGraphicTextGap(10);
            }
            boolean connected=p.path("online").asBoolean();
            if(!vacant&&!connected)online=false;
            boolean bot=p.path("bot").asBoolean();
            javafx.scene.Node action=tile(vacant?"Свободно":bot?"Готов":connected?"В сети":"Нет связи",138,44,14,false,vacant?SOFT:connected?MINT:"#ff717b",fill);
            if(host && (bot || i==list.size())){
                String who=p.path("name").asText();
                Button edit=game.button(bot?"Убрать":"Добавить бота",()->game.send(bot?"REMOVE_BOT":"ADD_BOT",who));
                edit.setStyle("-fx-padding: 9 4;-fx-font-size:14px;");
                edit.setPrefSize(138,44);action=edit;
            }
            grid.addRow(i+1,nameBox(name,mine),
                tile(vacant?"—":i==0?"Владелец":bot?"Бот":"Игрок",roleWidth,44,14,false,i==0?"#ffcf60":SOFT,fill),
                difficulty(p,host,fill),
                abilityCell(p,host,fill),
                action);
            if(teams)grid.add(teamChoice(p,mine || (host && bot),fill),5,i+1);
        }
        Button toggle=game.button(teams?"✓  2 × 2":"+  2 × 2",()->game.send("RULE","teams:"+!teams));
        if(teams)toggle.getStyleClass().add("primary");
        javafx.scene.Node mode=host?toggle:game.label(teams?"2 × 2":"Каждый за себя","muted");
        HBox header=game.line(game.label("Комната "+state.path("room").asText(),"title"),mode,spacer(),game.label(state.path("practice").asBoolean()?"Тренировка без рейтинга":"Рейтинговая игра","muted"),
            tile(list.size()+" / 4",86,38,17,false,MINT,DARK));
        String prompt=!online?"Ждём восстановления связи":list.size()<2?"Добавьте бота или ждите игрока":
            host?"Можно начинать матч":"Матч запустит владелец";
        boolean balanced=!teams || (red==2 && blue==2);
        if(teams && online)prompt="Красные "+red+"/2   ·   Синие "+blue+"/2"+(balanced?"":"   ·   Нужно 2 на 2");
        VBox actions=new VBox(8,game.label(prompt,"muted"));
        actions.setPrefWidth(300);actions.setAlignment(Pos.BOTTOM_RIGHT);
        if(host){
            Button start=wide(game.primary("Начать матч",()->game.send("START","")));
            start.setDisable(list.size()<2||!online||!balanced);actions.getChildren().add(start);
        }
        actions.getChildren().add(wide(game.button("Покинуть комнату",()->game.send("LEAVE",""))));
        game.show("WAIT",game.card(header,settings(state.path("modes"),host),grid,game.line(abilities(true),spacer(),actions)));
        game.last=state.toString();
    }
}












