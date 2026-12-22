package com.grapple.esl.auth;

import com.grapple.esl.common.ApiException;
import com.grapple.esl.company.CompanyRepository;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;

@Service
public class AuthService {
    public record Login(UserAccount user,String token) {}
    private final UserRepository users;
    private final JwtEncoder encoder;
    private final PasswordEncoder passwords;
    private final CompanyRepository companies;
    private final String dummy;

    public AuthService(UserRepository users,JwtEncoder encoder,PasswordEncoder passwords,CompanyRepository companies) {
        this.users=users;this.encoder=encoder;this.passwords=passwords;this.companies=companies;
        this.dummy=passwords.encode(UUID.randomUUID().toString());
    }
    public Login login(String email,String password) {
        UserAccount user=users.findByEmail(email.trim().toLowerCase(Locale.ROOT)).orElse(null);
        long now=System.currentTimeMillis();
        if(user==null) { passwords.matches(password,dummy);throw unauthorized(); }
        boolean inactiveCompany = !user.admin() && !companies.isActive(user.companyId());
        if(user.disabled()||inactiveCompany||user.lockedUntil()>now||!passwords.matches(password,user.passwordHash())) {
            if(!inactiveCompany&&!user.disabled()&&user.lockedUntil()<=now) users.failed(user.id(),now);
            throw unauthorized();
        }
        users.resetFailures(user.id());
        Instant issued=Instant.now(), expires=issued.plusSeconds(3600);
        String id=UUID.randomUUID().toString();
        JwtClaimsSet claims=JwtClaimsSet.builder().issuer(SecurityConfig.ISSUER).audience(java.util.List.of(SecurityConfig.AUDIENCE))
            .subject(user.id()).id(id).issuedAt(issued).expiresAt(expires).claim("role",user.role()).build();
        String token=encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(),claims)).getTokenValue();
        users.createSession(id,user.id(),expires.getEpochSecond());
        return new Login(user,token);
    }
    public void logout(UserAccount user,Jwt jwt) {
        users.revoke(jwt.getId(),user.id());
    }
    private ApiException unauthorized() { return new ApiException(HttpStatus.UNAUTHORIZED,"Invalid email or password. Try again later after repeated failed attempts."); }
}
