package war;

import jakarta.persistence.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import java.util.concurrent.*;
import org.springframework.boot.*;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.http.*;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@SpringBootApplication
public class Main {
    public static void main(String[] args) {
        if(args.length>0 && args[0].equals("client")) javafx.application.Application.launch(Game.class,args);
        else SpringApplication.run(Main.class,args);
    }
    @Bean SecurityFilterChain security(HttpSecurity http) throws Exception {
        // Stateless API. Protected handlers validate bearer tokens in Accounts.
        return http.csrf(c->c.disable()).authorizeHttpRequests(a->a.anyRequest().permitAll()).build();
    }
}
@Entity class Gamer {
    @Id String name;
    String passwordHash;
    int rating=1000, games, wins;
}
@Entity class Result {
    @Id @GeneratedValue Long id;
    public String player, room, matchId;
    public int points, delta, place;
    public long played;
}
interface Gamers extends JpaRepository<Gamer,String> {
    List<Gamer> findTop50ByOrderByRatingDescNameAsc();
}
interface Results extends JpaRepository<Result,Long> {
    List<Result> findTop20ByPlayerOrderByIdDesc(String name);
}
record Profile(String name,int rating,int games,int wins){
    Profile(Gamer g){this(g.name,g.rating,g.games,g.wins);}
}
record Credentials(@Pattern(regexp="[a-zA-Zа-яА-ЯёЁ0-9_]{3,16}") @NotNull String name,
                   @NotNull @Size(min=6,max=24) String password){}
record Session(String name,long expires){}
@Service
class Accounts {
    final Gamers users;
    final Results history;
    final BCryptPasswordEncoder encoder=new BCryptPasswordEncoder();
    final Map<String,Session> tokens=new ConcurrentHashMap<>();
    Accounts(Gamers users, Results history){this.users=users;this.history=history;}
    String verify(String token){
        Session s=tokens.get(token);
        if(s==null || s.expires()<System.currentTimeMillis()) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        return s.name();
    }
    synchronized String login(Credentials c,boolean register){
        Gamer g=users.findById(c.name()).orElse(null);
        if(register){
            if(g!=null) throw new ResponseStatusException(HttpStatus.CONFLICT);
            g=new Gamer(); g.name=c.name(); g.passwordHash=encoder.encode(c.password()); users.save(g);
        }else if(g==null || !encoder.matches(c.password(),g.passwordHash))
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        String token=UUID.randomUUID().toString();
        long now=System.currentTimeMillis();
        tokens.values().removeIf(s->s.expires()<now);
        tokens.put(token,new Session(g.name,now+86400000));
        return token;
    }
    List<Result> recent(String name){return history.findTop20ByPlayerOrderByIdDesc(name);}
    Gamer get(String name){return users.findById(name).orElseThrow();}
    List<Gamer> top(){return users.findTop50ByOrderByRatingDescNameAsc();}
    @Transactional
    public void finish(List<Result> rows){
        for(Result r:rows){
            Gamer g=users.findById(r.player).orElseThrow();
            g.games++; if(r.place==1) g.wins++;
            g.rating+=r.delta;
            history.save(r);
        }
    }
}
@RestController
class Api {
    final Accounts db;
    Api(Accounts db){this.db=db;}
    @PostMapping({"/auth/register","/auth/login"})
    Map<String,String> auth(@Valid @RequestBody Credentials c,jakarta.servlet.http.HttpServletRequest req){
        return Map.of("token",db.login(c,req.getRequestURI().endsWith("/register")));
    }
    @GetMapping("/users/me")
    Map<String,Object> me(@RequestHeader("Authorization") String header){
        String name=db.verify(header.startsWith("Bearer ")?header.substring(7):"");
        return Map.of("profile",new Profile(db.get(name)),
                      "history",db.recent(name));
    }
    @GetMapping("/leaderboard")
    List<Profile> leaders(){return db.top().stream().map(Profile::new).toList();}
}
