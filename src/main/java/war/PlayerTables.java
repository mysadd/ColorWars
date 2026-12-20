package war;

import com.fasterxml.jackson.databind.JsonNode;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import static war.Standings.*;

final class PlayerTables {
    static final String WHITE="#fff8e6", MINT="#ffcf38", SOFT="#bdb9ae";
    static final DateTimeFormatter DATE=DateTimeFormatter.ofPattern("dd.MM.yy   HH:mm").withZone(ZoneId.systemDefault());
    final Game game;
    final JsonNode items;
    final boolean profile;
    final int perPage,pages;
    final VBox card;
    final GridPane grid=new GridPane();
    final Label counter;
    final Button prev,next;
    final int[] widths;
    final String[] headers;

    PlayerTables(Game game,JsonNode data,boolean profile){
        this.game=game;
        this.profile=profile;
        items=profile?data.path("history"):data;
        perPage=profile?5:7;
        pages=Math.max(1,(items.size()+perPage-1)/perPage);
        widths=profile?new int[]{88,204,152,120,140}:new int[]{88,296,94,94,132};
        headers=profile?new String[]{"МЕСТО","ДАТА И ВРЕМЯ","КОМНАТА","ОЧКИ","РЕЙТИНГ ±"}:
            new String[]{"МЕСТО","ИГРОК","МАТЧИ","ПОБЕДЫ","РЕЙТИНГ"};
        card=game.card();
        card.setSpacing(10);
        HBox title=game.line(game.label(profile?"Мой профиль":"Рейтинг игроков","title"),spacer(),
            game.label(profile?game.user:"Топ-50", "logo"));
        card.getChildren().add(title);
        if(profile){
            var user=data.path("profile");
            int games=user.path("games").asInt(),wins=user.path("wins").asInt();
            HBox stats=new HBox(8);
            String[] names={"РЕЙТИНГ","МАТЧИ","ПОБЕДЫ","ДОЛЯ ПОБЕД"};
            String[] values={user.path("rating").asText(),""+games,""+wins,games==0?"—":"%.1f %%".formatted(100.0*wins/games)};
            for(int i=0;i<4;i++){
                VBox stat=new VBox(tile(names[i],174,24,11,false,SOFT,"transparent"),
                    tile(values[i],174,32,22,false,i==0?MINT:WHITE,"transparent"));
                stat.setStyle("-fx-background-color:#30302c;-fx-background-radius:0;-fx-padding:4 0;");
                stats.getChildren().add(stat);
            }
            card.getChildren().addAll(stats,game.label("История матчей","logo"));
        }
        grid.setHgap(0);grid.setVgap(4);
        card.getChildren().add(grid);
        prev=game.button("Назад",()->{});
        next=game.button("Далее",()->{});
        counter=game.label("","muted");
        Button back=game.primary("Вернуться в лобби",game::lobby);
        if(pages>1)card.getChildren().add(game.line(prev,counter,next,spacer(),back));
        else{back.setMaxWidth(Double.MAX_VALUE);card.getChildren().add(back);}
        page(0);
    }
    static Region spacer(){
        Region space=new Region();HBox.setHgrow(space,Priority.ALWAYS);return space;
    }
    void page(int index){
        prev.setDisable(index==0);next.setDisable(index==pages-1);
        prev.setOnAction(e->page(index-1));next.setOnAction(e->page(index+1));
        counter.setText((index+1)+" / "+pages);
        grid.getChildren().clear();
        if(items.isEmpty()){
            grid.add(tile(profile?"Завершите первый матч, чтобы увидеть результат.":"В рейтинге пока нет игроков.",
                720,84,16,false,SOFT,"#30302c"),0,0);
            return;
        }
        for(int i=0;i<5;i++)grid.add(tile(headers[i],widths[i],24,12,i==1,SOFT,"transparent"),i,0);
        grid.setMinHeight(28+Math.min(perPage,items.size())*49);
        for(int i=index*perPage;i<Math.min(items.size(),(index+1)*perPage);i++){
            var p=items.get(i);
            int place=profile?p.path("place").asInt():i+1;
            String name=p.path("name").asText();
            boolean mine=!profile && name.equals(game.user);
            String fill=mine?"#49412b":i%2==0?"#30302c":"#252522";
            int row=i%perPage+1;
            grid.add(tile(""+place,widths[0],45,18,false,place<=3?"#191917":WHITE,RANK[Math.min(place,4)]),0,row);
            if(profile){
                int change=p.path("delta").asInt();
                grid.add(tile(DATE.format(Instant.ofEpochMilli(p.path("played").asLong())),widths[1],45,15,true,WHITE,fill),1,row);
                grid.add(tile(p.path("room").asText(),widths[2],45,15,false,SOFT,fill),2,row);
                grid.add(tile(p.path("points").asText(),widths[3],45,17,false,WHITE,fill),3,row);
                grid.add(tile(change>0?"+"+change:(""+change).replace('-','−'),widths[4],45,17,false,
                    change>0?MINT:change<0?"#ff717b":SOFT,fill),4,row);
            }else{
                grid.add(nameBox(tile(name,widths[1],45,16,true,WHITE,fill),mine),1,row);
                grid.add(tile(p.path("games").asText(),widths[2],45,16,false,WHITE,fill),2,row);
                grid.add(tile(p.path("wins").asText(),widths[3],45,16,false,WHITE,fill),3,row);
                grid.add(tile(p.path("rating").asText(),widths[4],45,18,false,MINT,fill),4,row);
            }
        }
    }
}




