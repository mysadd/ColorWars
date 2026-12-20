package war;

import com.fasterxml.jackson.databind.JsonNode;
import javafx.geometry.*;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.shape.Circle;
import javafx.scene.paint.Color;

final class Standings {
    private static final int[] WIDTH={82,326,106,128};
    static final String[] RANK={"","#ffcf60","#bbcbe0","#ee935c","#43433e"};

    private static Label cell(String value,int col,boolean heading,String color,String fill){
        return tile(value,WIDTH[col],heading?28:54,heading?12:col==1?16:19,col==1,color,fill);
    }
    static Label tile(String value,int width,int height,int size,boolean left,String color,String fill){
        Label l=new Label(value);
        l.setAlignment(left?Pos.CENTER_LEFT:Pos.CENTER);
        l.setPadding(new Insets(0,left?16:0,0,left?16:0));
        l.setMinSize(width,height);
        l.setMaxSize(width,height);
        l.setStyle("-fx-font-size:"+size+"px;-fx-font-weight:bold;"+
            "-fx-background-radius:0;-fx-text-fill:"+color+";-fx-background-color:"+fill+";");
        return l;
    }

    static StackPane nameBox(Label player,boolean mine){
        StackPane box=new StackPane(player);
        if(mine){
            Label you=new Label("ВЫ");
            you.setStyle("-fx-background-color:transparent;-fx-text-fill:#ffcf38;-fx-font-size:11px;-fx-font-weight:bold;-fx-padding:3 7;-fx-background-radius:6;");
            StackPane.setAlignment(you,Pos.CENTER_RIGHT);
            StackPane.setMargin(you,new Insets(0,12,0,0));
            player.setPadding(new Insets(0,58,0,16));
            box.getChildren().add(you);
        }
        return box;
    }
    static VBox build(Game game,JsonNode state,boolean winner){
        boolean teams=state.path("modes").path("teams").asBoolean();
        GridPane grid=new GridPane();
        grid.setHgap(0);grid.setVgap(2);
        String[] titles={"МЕСТО","ИГРОК","ОЧКИ","РЕЙТИНГ ±"};
        for(int i=0;i<titles.length;i++)grid.add(cell(titles[i],i,true,"#bdb9ae","transparent"),i,0);
        int row=0;
        for(JsonNode r:state.path("results")){
            int place=r.path("place").asInt(),delta=r.path("delta").asInt();
            String name=r.path("player").asText();
            boolean mine=name.equals(game.user);
            String fill=mine?"#49412b":row%2==0?"#30302c":"#252522";
            Label player=cell(name,1,false,"#fff8e6",fill);
            for(JsonNode p:state.path("players"))if(name.equals(p.path("name").asText())){
                player.setGraphic(new Circle(6,Color.web(Game.colors[p.path(teams?"team":"id").asInt()])));
                player.setGraphicTextGap(10);
            }
            StackPane nameBox=nameBox(player,mine);
            grid.addRow(++row,cell(""+place,0,false,place==4?"white":"#191917",RANK[place]),nameBox,
                cell(r.path("points").asText(),2,false,place==1?"#ffcf38":"#fff8e6",fill),
                cell(delta>0?"+"+delta:(""+delta).replace('-','−'),3,false,
                    delta>0?"#ffcf38":delta<0?"#ff717b":"#abbad4",fill));
        }
        VBox back=game.rematchControls();
        if(teams){
            int red=state.get("teamScores").get(0).asInt(),blue=state.get("teamScores").get(1).asInt();
            String result=red==blue?"Ничья":red>blue?"Победили красные":"Победили синие";
            return game.card(game.label(result,"title"),
                game.label("Красные   "+red+"     :     "+blue+"   Синие","logo"),
                game.label("В таблице — личный вклад каждого игрока."+
                    (state.path("practice").asBoolean()?"  Тренировка без рейтинга.":""),"muted"),grid,back);
        }
        if(state.path("practice").asBoolean()){
            return game.card(game.label(winner?"Победа в тренировке!":"Итоги тренировки","title"),
                game.label("Матч с ботами не меняет рейтинг и не записывается в историю.","muted"),grid,back);
        }
        return game.card(game.label(winner?"Победа!":"Итоги матча","title"),grid,back);
    }
}












