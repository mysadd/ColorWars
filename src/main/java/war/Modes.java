package war;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/** Per-room modifiers. All mutations run on the arena event loop. */
final class Modes {
    public int duration=90,size=30;
    public boolean portals,closure,quake,rush,teams;
    public int[] gates={};
    public final Set<Integer> gold=new LinkedHashSet<>();
    public String event="";
    public int eventTicks,removed;
    private int next;
    private boolean nextRush;
    private final Room room;
    private final int[] queue=new int[1600];
    private final boolean[] before=new boolean[1600],after=new boolean[1600];

    Modes(Room room){this.room=room;}
    void configure(String command){
        if(room.ticks!=-1)return;
        String[] parts=command.split(":",2);
        if(parts.length!=2)return;
        String value=parts[1];
        switch(parts[0]){
            case "duration" -> {
                if(Set.of("30","60","90","120","180").contains(value))duration=Integer.parseInt(value);
            }
            case "size" -> {
                if(!Set.of("20","30","40").contains(value))return;
                size=Integer.parseInt(value);
                room.field=new int[size*size];
                room.players.forEach(p->p.spawn(size));
            }
            default -> {
                if(!value.equals("true")&&!value.equals("false"))return;
                boolean on=Boolean.parseBoolean(value);
                switch(parts[0]){
                    case "teams" -> room.teams(on);
                    case "portals" -> portals=on;
                    case "closure" -> closure=on;
                    case "quake" -> quake=on;
                    case "rush" -> rush=on;
                }
            }
        }
    }
    void start(){
        if(portals){
            int a=size/4,b=size-1-a;
            gates=new int[]{a*size+a,b*size+b,a*size+b,b*size+a};
        }
        next=ThreadLocalRandom.current().nextInt(10,17)*20;
        nextRush=rush && (!quake || ThreadLocalRandom.current().nextBoolean());
    }
    int exit(int pos){
        for(int i=0;i<gates.length;i++)if(pos==gates[i])return gates[i^1];
        return -1;
    }
    boolean occupied(int pos){
        for(var p:room.players)if(p.y*size+p.x==pos)return true;
        return false;
    }
    void enter(Room.Pawn p){
        int pos=p.y*size+p.x;
        if(!gold.isEmpty() && gold.remove(pos))p.bonus+=3;
        int dest=exit(pos);
        if(dest>=0 && !occupied(dest)){
            p.x=dest%size;p.y=dest/size;
            room.paint(p);
        }
    }
    // Only cells newly cut off from the outer edge change hands.
    void begin(Room.Pawn p){if(closure)reachable(p.id,before);}
    void finish(Room.Pawn p){
        if(!closure)return;
        reachable(p.id,after);
        for(int i=0;i<room.field.length;i++)
            if(before[i]&&!after[i]&&room.side(room.field[i])!=room.side(p.id))room.paintAt(p,i%size,i/size);
    }
    private int visit(int i,int id,boolean[] seen,int tail){
        if(!seen[i] && room.side(room.field[i])!=room.side(id)){seen[i]=true;queue[tail++]=i;}
        return tail;
    }
    private void reachable(int id,boolean[] seen){
        Arrays.fill(seen,false);
        int tail=0,end=size*size;
        for(int i=0;i<size;i++){
            tail=visit(i,id,seen,tail);
            tail=visit(end-size+i,id,seen,tail);
            tail=visit(i*size,id,seen,tail);
            tail=visit(i*size+size-1,id,seen,tail);
        }
        for(int head=0;head<tail;head++){
            int i=queue[head];
            if(i%size>0)tail=visit(i-1,id,seen,tail);
            if(i%size<size-1)tail=visit(i+1,id,seen,tail);
            if(i>=size)tail=visit(i-size,id,seen,tail);
            if(i<end-size)tail=visit(i+size,id,seen,tail);
        }
    }
    void tick(){
        if(!quake&&!rush)return;
        if(eventTicks>0 && --eventTicks==0){gold.clear();event="";removed=0;}
        if(--next!=0 || room.ticks<180)return;
        if(nextRush)scatter();else shake();
        if(quake&&rush)nextRush=!nextRush;
        next=ThreadLocalRandom.current().nextInt(18,26)*20;
    }
    void scatter(){
        event="GOLD";eventTicks=160;
        List<Integer> cells=new ArrayList<>();
        for(int i=0;i<room.field.length;i++)if(exit(i)<0&&!occupied(i))cells.add(i);
        Collections.shuffle(cells);
        gold.addAll(cells.subList(0,size/2));
    }
    void shake(){
        event="QUAKE";eventTicks=60;removed=0;
        for(var p:room.players){
            List<Integer> cells=new ArrayList<>();
            for(int i=0;i<room.field.length;i++)if(room.field[i]==p.id&&!occupied(i))cells.add(i);
            Collections.shuffle(cells);
            int n=Math.min(cells.size(),Math.round(p.score*.15f));
            for(int j=0;j<n;j++)room.field[cells.get(j)]=0;
            p.score-=n;removed+=n;
        }
    }
}


