package com.bahrdar_university.incident_reporting_system.security;
//UserDetailsServiceImpl በ Spring Security ውስጥ ተጠቃሚ login (sign in) ሲያደርግ የተጠቃሚውን መረጃ ከዳታቤዝ አምጥቶ ለ Spring Security የሚያቀርብ UserDetailsService implementation ነው።
import com.bahrdar_university.incident_reporting_system.business.entity.User;
import com.bahrdar_university.incident_reporting_system.business.repository.UserRepository;
import lombok.AllArgsConstructor;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
@AllArgsConstructor
@Service
public class UserDetailsServiceImpl implements UserDetailsService {

    private final UserRepository users;
    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        User user = users.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new UsernameNotFoundException(
                        "No account found with email: " + email));
        if (!user.isActive()) {
            throw new UsernameNotFoundException("Account is inactive.");
        }
        if (!user.hasLocalPassword()) {
            throw new UsernameNotFoundException("Invalid email or password.");
        }
        return new UserPrincipal(user);
    }
}
