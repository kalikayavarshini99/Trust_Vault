package com.trustvault.auth;

import com.trustvault.common.Emails;
import com.trustvault.user.UserRepository;

import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
public class AccountDetailsService implements UserDetailsService {

    private final UserRepository users;

    public AccountDetailsService(UserRepository users) {
        this.users = users;
    }

    @Override
    public UserDetails loadUserByUsername(String email) {
        return users.findByEmail(Emails.normalize(email))
                .map(user -> new AccountDetails(user.getId(), user.getEmail(), user.getPasswordHash(),
                        user.getRole().name(), user.isActive()))
                // DaoAuthenticationProvider turns this into the same BadCredentialsException as a
                // wrong password, after running a dummy hash so timing does not reveal the account.
                .orElseThrow(() -> new UsernameNotFoundException("No account"));
    }
}
