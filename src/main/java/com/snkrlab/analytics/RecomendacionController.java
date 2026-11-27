package com.snkrlab.analytics;

import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import jakarta.servlet.http.HttpServletRequest;

@RestController
public class RecomendacionController {
    private final RecomendacionService service;
    private final String cognitoIssuer;

    public RecomendacionController(RecomendacionService service,
            @Value("${app.seguridad.cognito-issuer}") String cognitoIssuer) {
        this.service = service;
        this.cognitoIssuer = cognitoIssuer;
    }

    @GetMapping("/api/v1/recomendaciones")
    public List<RecomendacionService.Recomendacion> obtener(
            @AuthenticationPrincipal Jwt jwt, HttpServletRequest request) {
        if (!request.getParameterMap().isEmpty())
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No se admiten parametros");
        if (jwt == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        boolean cognito = cognitoIssuer.equals(jwt.getClaimAsString("iss"));
        String usuario = cognito ? jwt.getSubject() : jwt.getClaimAsString("oid");
        if (usuario == null || usuario.isBlank())
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        return service.obtener(cognito ? "cognito:" + usuario : usuario);
    }
}
