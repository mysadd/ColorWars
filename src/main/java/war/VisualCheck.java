package war;

import javafx.scene.Scene;
import javafx.scene.input.*;
import javafx.scene.SnapshotParameters;
import java.io.*;

final class VisualCheck {
    static void run(Game game,Scene scene){
        var out=new StringWriter();game.out=new PrintWriter(out,true);
        for(String skill:new String[]{"BOMB","BRUSH"}){
            game.skill=skill;
            out.getBuffer().setLength(0);
            for(var code:new KeyCode[]{KeyCode.V,KeyCode.X,KeyCode.X,KeyCode.SHIFT}){
                scene.getOnKeyPressed().handle(new KeyEvent(KeyEvent.KEY_PRESSED,"","",code,false,false,false,false));
            }
            String sent=out.toString();
            if(sent.lines().count()!=2 || !sent.contains("\"type\":\""+skill+"\"")||!sent.contains("\"type\":\"BOOST\""))
                throw new IllegalStateException(sent);
            game.halt();
        }
        game.out=null;
        System.out.println("X / Shift controls OK");
        for(int width:new int[]{1366,1920,2560})for(int phase=0;phase<3;phase++){
            Room room=new Room("A1937");
            String[] names={game.user,"Anna","Mira","СеверныйВетер"};
            int count=phase==0?2:phase==1?4:3;
            for(int i=0;i<count;i++)room.add(names[i]);
            var me=room.find(game.user);
            if(phase==2)room.select(me,"BRUSH");
            int side=phase==0?20:phase==1?30:40;
            room.modes.configure("size:"+side);
            room.modes.portals=true;room.modes.closure=true;
            if(phase==1)room.teams(true);
            room.start();room.countdown=0;
            if(phase>0){
                room.ticks=phase==1?902:135;
                for(int y=0;y<30;y++)for(int x=0;x<30;x++){
                    int team=(x<14+(y/3)%4?0:1)+(y<13+(x/4)%4?0:2);
                    int dist=Math.min(x,29-x)+Math.min(y,29-y);
                    if(phase==2||dist<12+(x*7+y*5)%4)room.paintAt(room.players.get(team%count),x,y);
                }
                for(int i=0;i<count;i++){
                    var p=room.players.get(i);p.x=new int[]{10,21,8,24}[i];p.y=new int[]{8,5,21,25}[i];room.paint(p);
                }
                room.boost(me);room.activate(me,me.skill);
                for(int i=0;i<20;i++)room.step();
            }
            if(phase==1)room.modes.scatter();
            if(phase==2)room.modes.shake();
            var view=new MatchView(game);
            int height=width==1366?768:width*9/16;
            view.resize(width,height);view.layout();view.update(game.json.valueToTree(room.state()));view.draw(System.nanoTime());
            if(phase==2){
                long first=view.quakeAt;
                view.update(game.json.valueToTree(room.state()));
                if(first==0 || view.quakeAt!=first)throw new IllegalStateException("quake retrigger");
                view.draw(first+18000000);
                view.draw(first+400000000);
            }
            var opts=new SnapshotParameters();opts.setFill(Ink.black);
            var image=view.snapshot(opts,null);
            var pixels=new java.awt.image.BufferedImage(width,height,2);
            for(int y=0;y<height;y++)for(int x=0;x<width;x++)pixels.setRGB(x,y,image.getPixelReader().getArgb(x,y));
            try{javax.imageio.ImageIO.write(pixels,"png",new File("target/war-"+width+"-"+phase+".png"));}
            catch(IOException e){throw new UncheckedIOException(e);}
        }
    }
}




