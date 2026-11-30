package sn.farmerai.config;

import lombok.RequiredArgsConstructor;
import org.springframework.security.core.userdetails.User.UserBuilder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import sn.farmerai.repository.UserRepository;

import sn.farmerai.service.CurrentUserResolver;

@Service
@RequiredArgsConstructor
public class CustomUserDetailsService implements UserDetailsService {

    private final CurrentUserResolver currentUserResolver;

    @Override
    public UserDetails loadUserByUsername(String identifier) throws UsernameNotFoundException {
        var user = currentUserResolver.findByIdentifier(identifier)
                .orElseThrow(() -> new UsernameNotFoundException("Aucun utilisateur avec cet identifiant : " + identifier));

        String username = user.getTelephone() != null ? user.getTelephone() : user.getEmail();
        String password = user.getMotDePasseHash() != null ? user.getMotDePasseHash() : "{noop}PASSWORDLESS_ACCOUNT";
        String roleName = user.getRole() != null ? user.getRole().name() : "AGRICULTEUR";

        return org.springframework.security.core.userdetails.User.builder()
                .username(username)
                .password(password)
                .authorities("ROLE_" + roleName)
                .build();
    }
}
