package war;

import java.util.*;

class Room {
    final Modes modes=new Modes(this);
    final String code;
    final List<Pawn> players=new ArrayList<>();
    int[] field=new int[modes.size*modes.size];
    int ticks=-1, countdown;
    void boost(Pawn p){
        if(ticks>0 && countdown==0 && p.online && p.recharge==0){
            p.boost=100;
            p.recharge=300;
            p.cooldown=Math.min(p.cooldown,2);
        }
    }
    final Set<String> departed=new HashSet<>();
    boolean hasHumans(){return players.stream().anyMatch(p->!p.bot&&!departed.contains(p.name));}
    void depart(String name){departed.add(name);rematchVotes.clear();}
    final Set<String> rematchVotes=new HashSet<>();
    List<Result> results=List.of();

    String finishedId(){return results.getFirst().matchId;}
    boolean readyForRematch(){
        return ticks==0 && departed.isEmpty() && players.stream().allMatch(p->p.bot || (p.online && rematchVotes.contains(p.name)));
    }
    Room rematch(){
        if(!readyForRematch())throw new IllegalStateException("Missing rematch votes");
        Room next=waitingRoom();
        next.start();
        return next;
    }
    Room waitingRoom(){
        if(ticks!=0 || !hasHumans())throw new IllegalStateException("Room cannot reopen");
        // Fresh round: no shared mutable events, cooldowns or results with the previous match.
        Room next=new Room(code);
        next.modes.duration=modes.duration;
        next.modes.size=modes.size;
        next.modes.portals=modes.portals;
        next.modes.closure=modes.closure;
        next.modes.quake=modes.quake;
        next.modes.rush=modes.rush;
        next.modes.teams=modes.teams;
        next.field=new int[field.length];
        for(Pawn p:players){
            if(departed.contains(p.name))continue;
            Pawn copy=new Pawn(p.name,p.id,modes.size);
            copy.team=p.team;copy.bot=p.bot;copy.level=p.level;copy.skill=p.skill;
            copy.online=p.online;copy.offlineSince=p.offlineSince;
            next.players.add(copy);
        }
        return next;
    }
    Room(String code){this.code=code;}
    static class Pawn {
        public String name;
        public int x,y,id,score,bonus,team;
        int points(){return score+bonus;}
        public boolean online=true,bot;
        public Bot.Level level;
        String direction="";
        int cooldown;
        public int boost,recharge,skillWait,brushSteps,brushTicks;
        public String skill="BOMB";
        long offlineSince;
        Pawn(String name,int id,int size){
            this.name=name; this.id=id;spawn(size);
        }
        void spawn(int N){
            x=(id%2==0)?N-1:0; y=id>2?N-1:0;
        }
    }
    Pawn find(String name){return players.stream().filter(p->p.name.equals(name)).findFirst().orElse(null);}
    void add(String name){
        int id=1;
        for(Pawn p:players.stream().sorted(Comparator.comparingInt(a->a.id)).toList()){
            if(p.id==id) id++;
        }
        Pawn added=new Pawn(name,id,modes.size);
        if(modes.teams)added.team=countTeam(1)<=countTeam(2)?1:2;
        players.add(added);
        players.sort(Comparator.comparing(p->p.bot)); // Humans always precede bots.
    }
    // Keep the individual painter for contribution statistics; map to team for ownership.
    private final int[] sides={0,1,2,3,4};
    int side(int id){return sides[id];}
    long countTeam(int team){return players.stream().filter(p->p.team==team).count();}
    void teams(boolean enabled){
        if(ticks!=-1 || modes.teams==enabled)return;
        modes.teams=enabled;
        for(int i=0;i<players.size();i++)players.get(i).team=enabled?1+i%2:0;
    }
    void chooseTeam(String actor,String target,String side){
        if(!modes.teams || ticks!=-1 || !("1".equals(side)||"2".equals(side)))return;
        Pawn p=find(target);
        if(p==null || (p.bot?!players.getFirst().name.equals(actor):!actor.equals(target)))return;
        p.team=Integer.parseInt(side);
    }
    boolean balanced(){return countTeam(1)==2 && countTeam(2)==2;}
    int teamScore(int team){
        int sum=0;
        for(Pawn p:players)if(p.team==team)sum+=p.points();
        return sum;
    }
    boolean practice(){return !players.isEmpty() && players.getLast().bot;}
    void addBot(){
        if(ticks>=0 || players.isEmpty() || players.size()>=4)return;
        for(String name:List.of("Бот Рик","Бот Пикс","Бот Блиц")){
            if(find(name)!=null)continue;
            add(name);
            Pawn bot=find(name);
            bot.bot=true;
            bot.level=Bot.Level.MEDIUM;
            bot.skill=name.equals("Бот Пикс")?"BRUSH":"BOMB";
            players.remove(bot);
            players.add(bot);
            return;
        }
    }
    void setBotSkill(String name,String skill){
        Pawn p=find(name);
        if(p!=null && p.bot)select(p,skill);
    }
    void setBotLevel(String name,String value){
        Pawn p=find(name);
        if(ticks>=0 || p==null || !p.bot)return;
        for(Bot.Level level:Bot.Level.values())if(level.name().equals(value))p.level=level;
    }
    void removeBot(String name){
        if(ticks<0)players.removeIf(p->p.bot && p.name.equals(name));
    }
    void prune(){
        if(ticks>=0)return;
        players.removeIf(p->!p.online && System.currentTimeMillis()-p.offlineSince>15000);
        if(!players.isEmpty() && players.getFirst().bot)players.clear();
    }
    void select(Pawn p,String skill){
        if(ticks<0 && ("BOMB".equals(skill)||"BRUSH".equals(skill)))p.skill=skill;
    }
    void activate(Pawn p,String skill){
        if(ticks<=0 || countdown>0 || !p.online || p.skillWait!=0 || !p.skill.equals(skill))return;
        p.skillWait=300;
        if(skill.equals("BRUSH")){
            p.brushSteps=12;
            p.brushTicks=80;
        }else{
            modes.begin(p);
            for(int y=p.y-2;y<=p.y+2;y++)
                for(int x=p.x-2;x<=p.x+2;x++)paintAt(p,x,y);
            modes.finish(p);
        }
    }
    void paint(Pawn p){paintAt(p,p.x,p.y);}
    void paintAt(Pawn p,int x,int y){
        int N=modes.size;
        if(x<0||x>=N||y<0||y>=N)return;
        for(Pawn q:players)if(q!=p && q.x==x && q.y==y)return;
        int i=y*N+x,old=field[i];
        if(side(old)==side(p.id))return;
        for(Pawn other:players) if(other.id==old)other.score--;
        field[i]=p.id; p.score++;
    }
    void start(){
        if(ticks!=-1 || players.size()<2 || players.stream().anyMatch(p->!p.online))return;
        if(modes.teams){
            if(!balanced())return;
            int[] slots=new int[3];
            for(Pawn p:players){
                sides[p.id]=p.team;
                p.x=p.team==1?0:modes.size-1;
                p.y=slots[p.team]++==0?0:modes.size-1;
            }
        }
        modes.start();ticks=modes.duration*20; countdown=60;
        players.forEach(this::paint);
    }
    void move(Pawn p){
        int N=modes.size;
        int x=p.x,y=p.y;
        switch(p.direction){
            case "UP" -> y--;
            case "DOWN" -> y++;
            case "LEFT" -> x--;
            case "RIGHT" -> x++;
            default -> {return;}
        }
        if(x<0||y<0||x>=N||y>=N)return;
        for(Pawn other:players) if(other.x==x && other.y==y)return;
        modes.begin(p);
        if(p.brushSteps>0){
            // Two extra tiles perpendicular to the direction of travel.
            int dx=x-p.x,dy=y-p.y;
            paintAt(p,x-dy,y+dx);
            paintAt(p,x+dy,y-dx);
            if(--p.brushSteps==0)p.brushTicks=0;
        }
        p.x=x; p.y=y; paint(p);
        modes.enter(p);modes.finish(p);
    }
    boolean step(){
        if(ticks<=0)return false;
        if(countdown>0){countdown--;return false;}
        {
            // Rotate priority when two players target the same tile.
            for(int i=0;i<players.size();i++){
                Pawn p=players.get((ticks/4+i)%players.size());
                if(p.cooldown>0)p.cooldown--;
                if(p.bot && p.cooldown==0)Bot.choose(this,p);
                if(p.cooldown==0 && !p.direction.isEmpty()){
                    move(p);p.cooldown=p.boost>0?2:4;
                }
                if(p.skillWait>0)p.skillWait--;
                if(p.brushTicks>0 && --p.brushTicks==0)p.brushSteps=0;
                if(p.boost>0)p.boost--;
                if(p.recharge>0)p.recharge--;
            }
        }
        modes.tick();
        if(--ticks!=0)return false;
        String match=UUID.randomUUID().toString();
        results=players.stream().map(p->{
            Result r=new Result(); r.matchId=match; r.player=p.name; r.points=p.points();
            r.played=System.currentTimeMillis(); r.room=code; r.place=1;
            if(modes.teams){
                int diff=Integer.compare(teamScore(p.team),teamScore(3-p.team));
                r.place=diff<0?2:1;
                r.delta=practice()?0:10*diff;
            }else for(Pawn q:players){
                if(q.points()>p.points())r.place++;
                if(!practice())r.delta+=10*Integer.compare(p.points(),q.points());
            }
            return r;
        }).sorted(Comparator.comparingInt(r->r.place)).toList();
        return true;
    }
    Map<String,Object> state(){
        return Map.of("teamScores",modes.teams?List.of(teamScore(1),teamScore(2)):List.of(),"type",ticks<0?"WAIT":ticks==0?"END":countdown>0?"READY":"PLAY","room",code,
                "modes",modes,"practice",practice(),"players",players,"countdown",countdown,"field",field,"time",(ticks+19)/20,"results",results);
    }
}


















