package sn.farmerai.service;

import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Component;
import sn.farmerai.model.User;
import sn.farmerai.repository.UserRepository;

import java.util.List;
import java.util.Optional;

@Component
@RequiredArgsConstructor
public class CurrentUserResolver {

    private final UserRepository userRepository;

    /**
     * Résout l'utilisateur à partir d'un identifiant quelconque (numéro normalisé ou variante, ou email).
     */
    public Optional<User> findByIdentifier(String identifier) {
        if (identifier == null || identifier.isBlank()) {
            return Optional.empty();
        }
        String clean = identifier.trim();
        if (clean.contains("@")) {
            return userRepository.findByEmail(clean);
        }
        List<String> variants = PhoneNumberNormalizer.getVariants(clean);
        return userRepository.findFirstByTelephoneIn(variants);
    }

    /**
     * Résout l'utilisateur à partir du UserDetails fourni par Spring Security.
     */
    public Optional<User> resolveUser(UserDetails userDetails) {
        if (userDetails == null || userDetails.getUsername() == null) {
            return Optional.empty();
        }
        return findByIdentifier(userDetails.getUsername());
    }

    /**
     * Résout l'utilisateur authentifié depuis le SecurityContext courant.
     */
    public Optional<User> resolveCurrentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getPrincipal())) {
            return Optional.empty();
        }
        String principalName = auth.getName();
        return findByIdentifier(principalName);
    }

    /**
     * Vérifie de manière synchrone si l'utilisateur courant détient le rôle ADMIN.
     */
    public boolean isCurrentUserAdmin() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            return false;
        }
        return auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }
}
