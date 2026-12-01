package com.example.fatura.controller;

import com.example.fatura.model.Usuario;
import com.example.fatura.repository.UsuarioRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;

@RestController
@RequestMapping("/usuario")
public class UsuarioController {

    private final UsuarioRepository usuarioRepository;

    public UsuarioController(UsuarioRepository usuarioRepository) {
        this.usuarioRepository = usuarioRepository;
    }

    // mostra o cadastro de quem está logado
    @GetMapping
    public ResponseEntity<Usuario> login(Principal p) {
        OAuth2AuthenticationToken tok = (OAuth2AuthenticationToken) p;
        String login = tok.getPrincipal().getAttribute("login");

        return ResponseEntity.of(usuarioRepository.findByLogin(login));
    }
}
