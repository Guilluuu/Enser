package gal.usc.etse.es.shitRun.configuration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.core.io.Resource;

import java.io.InputStream;
import java.security.GeneralSecurityException;
import java.io.IOException;
import java.security.KeyPair;
import java.security.KeyStore;
import java.security.PrivateKey;

@Configuration
public class AuthenticationConfiguration {
    @Value("${keystore.location}")
    private Resource ksLocation;
    @Value("${keystore.password}")
    private String ksPassword;
    @Value("${keystore.private.password}")
    private String keyPassword;
    @Value("${keystore.private.name:jwt}")
    private String keyName;

    @Bean
    public PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    @Bean
    public AuthenticationManager authenticationManager(UserDetailsService userDetailsService, PasswordEncoder passwordEncoder) {
        DaoAuthenticationProvider authenticationProvider = new DaoAuthenticationProvider(username -> {
            var user = userDetailsService.loadUserByUsername(username);
            if (user instanceof gal.usc.etse.es.shitRun.model.entity.User entity
                    && entity.getGoogleSubject() != null) {
                throw new org.springframework.security.core.userdetails.UsernameNotFoundException(username);
            }
            return user;
        });
        authenticationProvider.setPasswordEncoder(passwordEncoder);

        return new ProviderManager(authenticationProvider);
    }

    @Bean
    public KeyPair jwtSignatureKeys() throws GeneralSecurityException, IOException {
        KeyStore ks = KeyStore.getInstance("PKCS12");
        try (InputStream input = ksLocation.getInputStream()) {
            ks.load(input, ksPassword.toCharArray());
        }

        return new KeyPair(ks.getCertificate(keyName).getPublicKey(), (PrivateKey) ks.getKey(keyName, keyPassword.toCharArray()));
    }
}
