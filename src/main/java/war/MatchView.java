package war;

import com.fasterxml.jackson.databind.JsonNode;
import javafx.animation.AnimationTimer;
import javafx.scene.canvas.*;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.text.*;
import java.util.*;
import static war.Ink.*;

final class MatchView extends Region {
    static final Color[] ink=Arrays.stream(Game.colors).map(Color::web).toArray(Color[]::new);
    final Canvas canvas=new Canvas();
    final GraphicsContext g=canvas.getGraphicsContext2D();
    final Game game;
    final int[] owner=new int[1600],previous=new int[1600];
    final long[] changed=new long[1600];
    final Map<Integer,Sprite> sprites=new LinkedHashMap<>();
    JsonNode state;
    int sideCells=30,area=900;
    long startAt,frame,quakeAt;
    boolean teams;
    static double tremor(long elapsed){
        double t=elapsed/360000000.0;
        return t<0 || t>=1?0:Math.pow(1-t,2);
    }
    final List<Sprite> ranking=new ArrayList<>();
    final AnimationTimer loop=new AnimationTimer(){
        public void handle(long now){
            if(getScene()==null){stop();return;}
            draw(System.nanoTime());
        }
    };
    MatchView(Game game){
        this.game=game;
        getChildren().add(canvas);
        setMinSize(0,0);setMaxSize(Double.MAX_VALUE,Double.MAX_VALUE);
        sceneProperty().addListener((o,a,b)->{if(b==null)loop.stop();else loop.start();});
    }
    protected void layoutChildren(){
        canvas.setWidth(getWidth());canvas.setHeight(getHeight());
    }
    static Canvas logo(int size){
        Canvas c=new Canvas(size,size);
        face(c.getGraphicsContext2D(),1,size*.5,size*.5,size,1,0,0);
        return c;
    }
    static double mix(double a,double b,double t){return a+(b-a)*t;}
    static double clamp(double t){return Math.max(0,Math.min(1,t));}
    static class Sprite {
        String name;
        int team;
        int color(){return team==0?id:team;}
        int bonus;
        int points(){return score+bonus;}
        boolean me,online;
        int id,x,y,dx,dy,score,boost,recharge,waitTicks,steps,remaining;
        boolean brush;
        double fromX,fromY,shown,ms;
        long since,react;
        double fraction(long now){
            if(ms==0)return 1;
            double t=clamp((now-since)/1e6/ms);
            return t+.11*t*(1-t)*(2*t-1);
        }
        void read(JsonNode p,long now,String user){
            int nx=p.get("x").asInt(),ny=p.get("y").asInt();
            if((p.path("boost").asInt()>boost || p.path("skillWait").asInt()>waitTicks)&&name!=null)react=now;
            team=p.path("team").asInt();bonus=p.path("bonus").asInt();score=p.get("score").asInt();boost=p.path("boost").asInt();recharge=p.path("recharge").asInt();
            brush="BRUSH".equals(p.path("skill").asText());
            waitTicks=p.path("skillWait").asInt();steps=p.path("brushSteps").asInt();remaining=p.path("brushTicks").asInt();
            online=p.get("online").asBoolean();
            if(name==null){
                name=p.get("name").asText();id=p.get("id").asInt();me=name.equals(user);
                x=nx;y=ny;shown=score;
            }else if(nx!=x || ny!=y){
                double t=fraction(now);
                fromX=mix(fromX,x,t);fromY=mix(fromY,y,t);
                dx=Integer.signum(nx-x);dy=Integer.signum(ny-y);
                ms=boost>0?100:200;
                if(Math.abs(nx-x)+Math.abs(ny-y)>2)ms=0;
                x=nx;y=ny;since=now;
            }
        }
    }
    void update(JsonNode m){
        long now=System.nanoTime();
        if(state!=null && state.path("countdown").asInt()>0 && m.path("countdown").asInt()==0)startAt=now;
        JsonNode modes=m.path("modes");
        teams=modes.path("teams").asBoolean();
        if("QUAKE".equals(modes.path("event").asText()) && modes.path("eventTicks").asInt()>=54 &&
            (state==null || !"QUAKE".equals(state.path("modes").path("event").asText())))quakeAt=now;
        sideCells=m.path("modes").path("size").asInt(30);
        area=sideCells*sideCells;
        ranking.clear();
        for(var p:m.get("players")){
            Sprite s=sprites.computeIfAbsent(p.get("id").asInt(),k->new Sprite());
            s.read(p,now,game.user);ranking.add(s);
        }
        for(int i=0;i<area;i++){
            int value=m.get("field").get(i).asInt();
            if(teams && value!=0)value=sprites.get(value).team;
            if(value!=owner[i]){
                previous[i]=owner[i];owner[i]=value;changed[i]=state==null?0:now;
            }
        }
        ranking.sort(Comparator.comparingInt((Sprite s)->s.points()).reversed());
        if(teams)ranking.sort(Comparator.comparingInt(s->s.team));
        state=m;
    }
    void rect(Color c,double x,double y,double w,double h){
        g.setFill(c);g.fillRect(x,y,w,h);
    }
    void txt(String t,double x,double y,int n,Color c,double w){type(g,t,x,y,n,c,w);}
    void right(String t,double x,double y,int n,Color c,double w){
        g.setTextAlign(TextAlignment.RIGHT);txt(t,x,y,n,c,w);g.setTextAlign(TextAlignment.LEFT);
    }
    static final Color marker=Color.web("#bcb8a8"),seam=Color.web("#383832");
    javafx.scene.image.WritableImage neutral;
    void field(double u,long now){
        if(neutral==null||neutral.getWidth()!=sideCells*u){
            Canvas grid=new Canvas(sideCells*u,sideCells*u);
            var b=grid.getGraphicsContext2D();
            b.setFill(ink[0]);b.fillRect(0,0,sideCells*u,sideCells*u);
            b.setFill(marker);
            for(int i=1;i<sideCells;i++)for(int j=1;j<sideCells;j++){
                double r=(i%5==0 && j%5==0)?u*.12:u*.038;
                b.fillRect(i*u-r,j*u-.75,2*r,1.5);
                b.fillRect(i*u-.75,j*u-r,1.5,2*r);
            }
            neutral=grid.snapshot(null,null);
        }
        g.drawImage(neutral,0,0);
        // A single flat run per contiguous colour. No stroke between allied cells.
        for(int y=0;y<sideCells;y++){
            for(int x=0;x<sideCells;){
                int id=owner[y*sideCells+x],end=x+1;
                while(end<sideCells && owner[y*sideCells+end]==id)end++;
                if(id!=0)rect(ink[id],x*u,y*u,(end-x)*u,u);
                x=end;
            }
        }
        for(int y=0;y<sideCells;y++)for(int x=0;x<sideCells;x++){
            int i=y*sideCells+x,id=owner[i];
            double a=x*u,b=y*u;
            if(id==0)continue;
            if(x>0 && owner[i-1]!=0 && owner[i-1]!=id)rect(seam,a-1,b,2,u);
            if(y>0 && owner[i-sideCells]!=0 && owner[i-sideCells]!=id)rect(seam,a,b-1,u,2);
            double t=clamp((now-changed[i])/220e6);
            if(t<1){
                double k=(1-t)*u;
                rect(ink[previous[i]],a,b,k,k);
                g.setGlobalAlpha((1-t)*.78);rect(Color.WHITE,a,b,u,u);g.setGlobalAlpha(1);
            }
        }
    }
    void avatar(Sprite s,double u,long now){
        double t=s.fraction(now),x=(mix(s.fromX,s.x,t)+.5)*u,y=(mix(s.fromY,s.y,t)+.5)*u;
        double pulse=1-clamp((now-s.react)/350e6);
        g.save();g.translate(x,y);
        if(!s.online)g.setGlobalAlpha(.48);
        double k=Math.sin(t*Math.PI)*.10;
        g.scale(1+Math.abs(s.dx)*k,1+Math.abs(s.dy)*k);
        if(s.boost>0 && t<1){
            g.save();g.rotate(Math.toDegrees(Math.atan2(s.dy,s.dx)));
            for(int i=-1;i<=1;i++)rect(paper,-u*(1.6-.28*Math.abs(i)),i*u*.24-1,u*.65,2);
            g.restore();
        }
        face(g,s.color(),0,0,u*(1.44+pulse*.35),s.dx,s.dy,pulse);
        g.restore();
        double width=Math.min(152,20+s.name.length()*8.3),tx=Math.max(width/2,Math.min(sideCells*u-width/2,x));
        double gap=u*.84+12;
        boolean below=y<gap+25;
        for(Sprite other:sprites.values()){
            if(other==s)continue;
            double otherX=(other.x+.5)*u,otherY=(other.y+.5)*u;
            if(Math.abs(otherX-tx)<width/2+u && Math.abs(y-gap-10-otherY)<u+10 && y+gap+23<sideCells*u)
                below=true;
        }
        double ty=below?y+gap:y-gap-21;
        Color bg=s.me?gold:black;
        if(s.me){
            g.setFill(black);g.fillPolygon(new double[]{x-6,x+6,x},new double[]{below?ty:ty+21,below?ty:ty+21,below?ty-6:ty+27},3);
        }
        rect(black,tx-width/2-1,ty-1,width+2,23);
        rect(bg,tx-width/2,ty,width,21);
        g.setTextAlign(TextAlignment.CENTER);txt(s.name,tx,ty+15,13,s.me?black:paper,width-7);g.setTextAlign(TextAlignment.LEFT);
    }
    void draw(long now){
        if(state==null)return;
        double w=canvas.getWidth(),h=canvas.getHeight();
        if(w<400||h<200)return;
        double dt=Math.min(.1,(now-frame)/1e9);frame=now;
        boolean split=w/h>=1.62;
        double scale=Math.min(h/720,w/(split?1280:1020));
        double u=Math.floor(Math.min(h-50*scale,w-(split?572:354)*scale)/sideCells);
        double side=u*sideCells,y=Math.round((h-side)/2),left=Math.round((w-side-(split?0:315*scale))/2);
        g.clearRect(0,0,w,h);
        double elapsed=now-quakeAt;
        double amplitude=quakeAt==0?0:Math.min(5,u*.19)*tremor(now-quakeAt);
        g.save();g.translate(left+Math.rint(amplitude*Math.sin(elapsed/10500000.0)),
                             y+Math.rint(.7*amplitude*Math.cos(elapsed/7900000.0)));
        field(u,now);
        landmarks(u,now);
        for(Sprite s:sprites.values())if(!s.me)avatar(s,u,now);
        for(Sprite s:sprites.values())if(s.me)avatar(s,u,now);
        int n=(state.path("countdown").asInt()+19)/20;
        if(n>0 || (startAt!=0 && now-startAt<450000000L)){
            g.setTextAlign(TextAlignment.CENTER);
            txt(n>0?String.valueOf(n):"СТАРТ",side/2,side/2+40,105,black,side*.67);
        }
        g.restore();
        Sprite self=null;
        for(Sprite s:ranking){s.shown+=(s.score-s.shown)*(1-Math.exp(-dt*15));if(s.me)self=s;}
        if(self==null)return;
        if(split){
            double rail=(left/scale-238)/2;
            g.save();g.translate(rail*scale,(h-670*scale)/2);g.scale(scale,scale);
            mark(g,0,18,.86);
            scores(212);
            txt("КОМНАТА  "+state.path("room").asText(),0,657,14,gray,155);
            right(game.ping<0?"— мс":game.ping+" мс",238,657,15,gray,80);g.restore();
            g.save();g.translate(left+side+rail*scale,(h-670*scale)/2);g.scale(scale,scale);
            timer(24,now);
            events(144);actions(self,243,99);
            txt("WASD   /   СТРЕЛКИ",0,657,15,gray,230);g.restore();
        }else{
            g.save();g.translate(left+side+39*scale,(h-670*scale)/2);g.scale(scale,scale);
            mark(g,0,10,.72);
            right(state.path("room").asText(),238,35,16,paper,98);
            right(game.ping<0?"— мс":game.ping+" мс",238,60,14,gray,95);
            timer(109,now);scores(202);events(446);actions(self,472,83);
            txt("WASD   /   СТРЕЛКИ",0,657,14,gray,230);g.restore();
        }
    }
    void landmarks(double u,long now){
        int idx=0;
        var modes=state.path("modes");
        for(var gate:modes.path("gates")){
            int i=gate.asInt();double x=(i%sideCells+.5)*u,y=(i/sideCells+.5)*u;
            dot(g,black,x,y,u*.66);
            Color rim=idx<2?Color.web("#70f6ff"):Color.web("#ffaaff");
            g.setStroke(rim);g.setLineWidth(Math.max(1.5,u*.09));
            g.strokeOval(x-.52*u,y-.52*u,u*1.04,u*1.04);
            g.setTextAlign(TextAlignment.CENTER);
            txt(idx++<2?"A":"B",x,y+u*.21,(int)(u*.64),rim,u*.7);
            g.setTextAlign(TextAlignment.LEFT);
        }
        for(var coin:modes.path("gold")){
            int i=coin.asInt();
            g.save();g.translate((i%sideCells+.5)*u,(i/sideCells+.5)*u);g.rotate(45);
            double r=u*(.36+.04*Math.sin(now/140e6));
            rect(black,-r,-r,2*r,2*r);rect(gold,-.7*r,-.7*r,1.4*r,1.4*r);rect(paper,-.45*r,-.45*r,.5*r,.5*r);
            g.restore();
        }
    }
    void events(int y){
        var modes=state.path("modes");
        String event=modes.path("event").asText();
        int sec=(modes.path("eventTicks").asInt()+19)/20;
        if(event.equals("GOLD"))txt("Золото +3  /  "+sec+" с",0,y,17,gold,238);
        else if(event.equals("QUAKE"))txt("Землетрясение  −"+modes.path("removed").asInt()+" кл.",0,y,16,ink[1],238);
        else if(modes.path("closure").asBoolean()||modes.path("portals").asBoolean())
            txt((modes.path("closure").asBoolean()?"Замыкание  ":"")+(modes.path("portals").asBoolean()?"Порталы A/B":""),0,y,14,gray,238);
    }
    void timer(int y,long now){
        int sec=state.get("time").asInt();
        txt("ОСТАЛОСЬ",0,y,15,gray,230);
        txt("%02d:%02d".formatted(sec/60,sec%60),-2,y+67,76,
            sec<=10?ink[1].interpolate(paper,.22+.22*Math.sin(now/125e6)):paper,235);
    }
    void scores(int y){
        int total=0;
        rect(rule,0,y+15,238,10);
        double start=0;
        for(Sprite s:ranking){
            total+=s.score;double len=238*s.shown/area;rect(ink[s.color()],start,y+15,len,10);start+=len;
        }
        txt("ИГРОКИ",0,y,15,paper,80);right("Свободно "+(area-total),238,y,14,gray,156);
        if(teams){
            for(int team=1;team<=2;team++){
                int base=y+52+(team-1)*96;
                txt(team==1?"КРАСНЫЕ":"СИНИЕ",0,base,16,ink[team],130);
                right(""+state.path("teamScores").path(team-1).asInt(),238,base,21,ink[team],75);
                for(Sprite s:ranking)if(s.team==team){
                    base+=27;
                    face(g,team,11,base-5,21,0,0,0);
                    txt(s.name+(s.me?" · вы":s.online?"":" · нет связи"),28,base,14,s.me?gold:paper,132);
                    right(""+s.points(),238,base,15,paper,65);
                }
            }
            return;
        }
        int rank=1;
        for(int i=0;i<ranking.size();i++){
            Sprite s=ranking.get(i);
            if(i>0&&s.points()!=ranking.get(i-1).points())rank=i+1;
            double b=y+61+i*48;
            if(rank==1){
                g.setFill(gold);
                g.fillPolygon(new double[]{0,4,8,12,16,14,2},new double[]{b-13,b-9,b-16,b-9,b-13,b-2,b-2},7);
            }else txt(""+rank,0,b,16,gray,16);
            face(g,s.id,36,b-6,27,0,0,0);
            txt(s.name,57,b,17,s.me?gold:paper,124);
            right(""+s.points(),238,b,22,ink[s.id],53);
            txt(!s.online?"Нет связи":(s.me?"ВЫ   ":"")+"%.1f %%".formatted(100.0*s.score/area)+(s.bonus>0?"  +"+s.bonus:""),57,b+16,12,gray,153);
        }
    }
    void actions(Sprite s,int y,int gap){
        skill(y,"BOOST","SHIFT","Разгон ×2",s.boost,s.recharge,100,0);
        skill(y+gap,s.brush?"BRUSH":"BOMB","X",s.brush?"Кисть":"Бомба 5×5",s.remaining,s.waitTicks,80,s.steps);
    }
    void skill(int y,String kind,String key,String name,int active,int wait,int duration,int steps){
        Color color=active>0?gold:wait==0?paper:gray;
        icon(g,kind,25,y+29,43,color);
        txt(name,59,y+20,17,color,116);
        rect(color,181,y,57,25);
        g.setTextAlign(TextAlignment.CENTER);txt(key,209,y+18,15,black,54);g.setTextAlign(TextAlignment.LEFT);
        String hint=active>0?(steps>0?steps+" шаг.":"Активно")+" · "+((active+19)/20)+" с":wait>0?"Через "+((wait+19)/20)+" с":"Готово";
        txt(hint,59,y+43,14,color,176);
        double f=active>0?active/(double)duration:1-wait/(kind.equals("BOOST")?200.0:300.0);
        rect(rule,59,y+54,179,4);rect(color,59,y+54,179*clamp(f),4);
    }
}




