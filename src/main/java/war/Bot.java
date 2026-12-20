package war;

import java.util.concurrent.ThreadLocalRandom;


/** A bot chooses inputs only. Room owns the movement and scoring rules. */
final class Bot {
    enum Level {
        EASY("Лёгкий",1,5.5), MEDIUM("Средний",5,1.7), HARD("Сложный",8,.35);
        final String label;
        final int depth;
        final double noise;
        Level(String label,int depth,double noise){
            this.label=label;this.depth=depth;this.noise=noise;
        }
    }
    static final String[] DIR={"UP","RIGHT","DOWN","LEFT"};
    static final int[] X={0,1,0,-1}, Y={-1,0,1,0};
    static boolean inside(Room r,int x,int y){return x>=0 && y>=0 && x<r.modes.size && y<r.modes.size;}
    static int value(Room r,Room.Pawn p,int x,int y){
        if(!inside(r,x,y))return 0;
        int pos=y*r.modes.size+x;
        if(!r.modes.gold.isEmpty() && r.modes.gold.contains(pos))return 9;
        int id=r.field[pos];
        return r.side(id)==r.side(p.id)?0:id==0?2:p.level==Level.HARD?4:3;
    }
    static void choose(Room r,Room.Pawn p){
        var random=ThreadLocalRandom.current();
        Level level=p.level;
        double best=-1;
        int selected=-1;
        for(int i=0;i<4;i++){
            int x=p.x+X[i],y=p.y+Y[i];
            if(!inside(r,x,y))continue;
            boolean blocked=false;
            for(Room.Pawn q:r.players)if(q.x==x && q.y==y)blocked=true;
            if(blocked)continue;
            double score=random.nextDouble(level.noise)+(p.direction.equals(DIR[i])?(level==Level.HARD?.65:1.4):0);
            for(int j=1;j<=level.depth && inside(r,x,y);j++,x+=X[i],y+=Y[i]){
                score+=value(r,p,x,y)/(double)j;
                if(p.brushSteps>0)score+=(value(r,p,x+Y[i],y+X[i])+value(r,p,x-Y[i],y-X[i]))/(double)j;
            }
            if(level==Level.HARD){
                // Account for a turn after the next step, even at dead ends.
                int nx=p.x+X[i],ny=p.y+Y[i];
                score+=.45*Math.max(value(r,p,nx+Y[i],ny+X[i]),value(r,p,nx-Y[i],ny-X[i]));
            }
            if(score>best){best=score;selected=i;}
        }
        p.direction=selected<0?"":DIR[selected];
        if(selected<0)return;
        if(p.skillWait==0){
            int gain=0;
            for(int y=p.y-2;y<=p.y+2;y++)for(int x=p.x-2;x<=p.x+2;x++)gain+=value(r,p,x,y);
            boolean use=switch(level){
                case EASY -> random.nextInt(55)==0;
                case MEDIUM -> gain>=33;
                case HARD -> p.skill.equals("BRUSH")?best>=4:gain>=36;
            };
            if(use || r.ticks<40)r.activate(p,p.skill);
        }
        if(p.recharge==0){
            boolean sprint=switch(level){
                case EASY -> random.nextInt(60)==0;
                case MEDIUM -> p.brushSteps>0 || random.nextInt(14)==0;
                case HARD -> p.brushSteps>0 || best>=4 || r.ticks<100;
            };
            if(sprint)r.boost(p);
        }
    }
}






