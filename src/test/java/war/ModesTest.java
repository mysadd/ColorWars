package war;

import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ModesTest {
    Room room(int n){
        Room r=new Room("MAP");r.add("Human");r.add("Friend");r.modes.configure("size:"+n);
        return r;
    }
    @Test void dimensionsAndTime(){
        for(int size:new int[]{20,30,40})for(int duration:new int[]{30,60,90,120,180}){
            Room r=room(size);r.modes.configure("duration:"+duration);
            r.modes.configure("duration:31");r.modes.configure("size:50");
            r.start();r.modes.configure("size:10");r.modes.configure("duration:1");
            assertEquals(size*size,r.field.length);assertEquals(size-1,r.players.getLast().x);
            assertEquals(duration*20,r.ticks);
            for(int i=1;i<60+duration*20;i++)assertFalse(r.step());
            assertTrue(r.step());
        }
    }
    @Test void loop(){
        Room r=room(20);r.modes.closure=true;r.start();
        var p=r.players.getFirst();var other=r.players.getLast();
        r.paintAt(other,3,3);
        for(int i=2;i<=5;i++){
            r.paintAt(p,2,i);r.paintAt(p,5,i);r.paintAt(p,i,2);
            if(i!=3)r.paintAt(p,i,5);
        }
        assertEquals(0,r.field[84]);assertEquals(2,r.field[63]);
        p.x=2;p.y=5;p.direction="RIGHT";r.move(p);
        assertEquals(1,r.field[84]);assertEquals(1,r.field[63]);assertEquals(1,other.score);
        assertEquals(0,r.field[123]);
        r.paintAt(other,3,3);p.direction="DOWN";r.move(p);assertEquals(2,r.field[63]);
    }
    @Test void portal(){
        Room r=room(20);r.modes.portals=true;r.start();var p=r.players.getFirst();
        p.x=4;p.y=5;p.direction="RIGHT";r.move(p);
        assertEquals(14,p.x);assertEquals(14,p.y);assertEquals(1,r.field[105]);
        p.x=4;p.y=5;r.players.getLast().x=14;r.players.getLast().y=14;r.move(p);
        assertEquals(5,p.x);
    }
    @Test void events(){
        Room r=room(20);r.start();r.countdown=0;
        var p=r.players.getFirst();
        for(int x=1;x<18;x++)r.paintAt(p,x,0);
        r.modes.shake();assertEquals(15,p.score);assertEquals(1,r.field[0]);
        r.modes.rush=true;r.modes.scatter();assertEquals(10,r.modes.gold.size());
        r.modes.gold.add(1);p.direction="RIGHT";r.move(p);assertEquals(3,p.bonus);
        r.modes.enter(p);assertEquals(3,p.bonus);
        p.direction="";for(int i=0;i<160;i++)r.step();
        assertTrue(r.modes.gold.isEmpty());
        r.ticks=1;r.step();assertEquals(p.score+3,r.results.getFirst().points);
    }
    @Test void allModesWithBots(){
        for(int size:new int[]{20,30,40}){
            Room r=room(size);r.addBot();r.addBot();
            for(String key:List.of("closure","portals","quake","rush"))r.modes.configure(key+":true");
            r.start();Set<String> events=new HashSet<>();
            while(r.ticks>0){
                r.step();events.add(r.modes.event);
                for(var p:r.players)assertEquals(p.score,Arrays.stream(r.field).filter(x->x==p.id).count());
            }
            assertTrue(events.containsAll(List.of("QUAKE","GOLD")));
        }
    }
}
