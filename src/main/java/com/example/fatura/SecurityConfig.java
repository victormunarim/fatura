package com.example.fatura;

import com.example.fatura.model.Usuario;
import com.example.fatura.repository.UsuarioRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private final UsuarioRepository usuarioRepository;

    public SecurityConfig(UsuarioRepository usuarioRepository) {
        this.usuarioRepository = usuarioRepository;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http.authorizeHttpRequests(authorize -> authorize
                        .requestMatchers("/usuario", "/compras/**", "/faturas/**", "/ws", "/h2-console/**").authenticated()
                        .anyRequest().permitAll()
                )
                .oauth2Login(oauth2 -> oauth2
                        .successHandler((request, response, authentication) -> {
                            DefaultOAuth2User user = (DefaultOAuth2User) authentication.getPrincipal();
                            String username = user.getAttribute("login");

                            // cria o cadastro no primeiro login
                            if (usuarioRepository.findByLogin(username).isEmpty()) {
                                Usuario usuario = new Usuario();
                                usuario.setLogin(username);
                                usuario.setNome(user.getAttribute("name"));
                                usuario.setEmail(user.getAttribute("email"));
                                usuarioRepository.save(usuario);
                            }

                            response.sendRedirect("/usuario");
                        })
                )
                .logout(logout -> logout
                        .logoutSuccessUrl("/")
                        .invalidateHttpSession(true)
                        .clearAuthentication(true)
                        .deleteCookies("JSESSIONID")
                )
                // sem isto, POST e DELETE da API respondem 403 mesmo com o usuário logado
                .csrf(csrf -> csrf.disable())
                // o console do H2 usa frames
                .headers(headers -> headers.frameOptions(frame -> frame.sameOrigin()));

        return http.build();
    }
}
