package farm;

import com.auth0.jwt.JWT;
import com.auth0.jwt.algorithms.Algorithm;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.io.IOException;
import java.time.Instant;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.*;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.filter.OncePerRequestFilter;

@SpringBootApplication
@EnableScheduling
public class Market {
    public static void main(String[] args) { SpringApplication.run(Market.class,args); }
}

record Actor(String email,String kind) {
    void farmer(){ if(!kind.equals("FARMER")) throw new Denied(); }
    void buyer(){ if(kind.equals("FARMER")) throw new Denied(); }
}
@ResponseStatus(org.springframework.http.HttpStatus.FORBIDDEN)
class Denied extends RuntimeException {}

@Component
class Tokens extends OncePerRequestFilter {
    final Algorithm algorithm;
    Tokens(@Value("${JWT_SECRET:}") String key, org.springframework.core.env.Environment env){
        if(key.isBlank() && env.getActiveProfiles().length==0) key=UUID.randomUUID().toString();
        if(key.length()<32) throw new IllegalArgumentException("Set JWT_SECRET to 32+ characters");
        algorithm=Algorithm.HMAC256(key);
    }
    String issue(Actor user){
        return JWT.create().withSubject(user.email()).withClaim("kind",user.kind())
            .withExpiresAt(Instant.now().plusSeconds(28800)).sign(algorithm);
    }
    protected void doFilterInternal(HttpServletRequest req,HttpServletResponse res,FilterChain chain)
            throws IOException,ServletException {
        String path=req.getRequestURI();
        if(req.getMethod().equals("GET") && path.matches("/(|index\\.html|fields\\.svg|assets/[a-zA-Z0-9_.-]+)")){
            chain.doFilter(req,res);
            return;
        }
        if(!path.matches("/api/auth/(login|register)") && !(req.getMethod().equals("GET") && path.equals("/api/products"))){
            try {
                String header=req.getHeader("Authorization");
                if(header==null || !header.startsWith("Bearer ")) throw new Denied();
                var token=JWT.require(algorithm).build().verify(header.substring(7));
                req.setAttribute("actor",new Actor(token.getSubject(),token.getClaim("kind").asString()));
            } catch(RuntimeException ex){ res.setStatus(401); return; }
        }
        chain.doFilter(req,res);
    }
}

@RestControllerAdvice
class Errors {
    @ExceptionHandler({IllegalArgumentException.class,org.springframework.dao.DuplicateKeyException.class})
    @ResponseStatus(org.springframework.http.HttpStatus.CONFLICT)
    Map<String,String> conflict(Exception ex){
        return Map.of("message",ex instanceof IllegalArgumentException ? ex.getMessage() : "Already registered or processed");
    }
}

@RestController @Profile({"default","auth"})
@RequestMapping("/api/auth")
class AuthService {
    final JdbcTemplate db;
    final Tokens tokens;
    final BCryptPasswordEncoder bcrypt=new BCryptPasswordEncoder();
    AuthService(JdbcTemplate db,Tokens tokens){ this.db=db; this.tokens=tokens; }
    record Signup(@NotBlank @Email @Size(max=180) String email,@NotBlank @Size(min=8,max=64) String password,
                  @NotBlank @Size(max=100) String name,@NotNull @Pattern(regexp="FARMER|CUSTOMER|RETAILER|WHOLESALER") String kind){}
    record Login(@NotBlank String email,@NotBlank String password){}
    @PostMapping("/register")
    Object register(@Valid @RequestBody Signup s){
        String mail=s.email.toLowerCase(Locale.ROOT);
        db.update("insert into accounts values(?,?,?,?)",mail,s.name,bcrypt.encode(s.password),s.kind);
        return session(mail,s.kind,s.name);
    }
    @PostMapping("/login")
    Object login(@Valid @RequestBody Login s){
        String mail=s.email.toLowerCase(Locale.ROOT);
        var rows=db.queryForList("select * from accounts where email=?",mail);
        if(rows.isEmpty() || !bcrypt.matches(s.password,(String)rows.get(0).get("password_hash"))) throw new Denied();
        return session(mail,(String)rows.get(0).get("kind"),(String)rows.get(0).get("display_name"));
    }
    Object session(String mail,String kind,String name){
        return Map.of("token",tokens.issue(new Actor(mail,kind)),"kind",kind,"name",name,"email",mail);
    }
}
