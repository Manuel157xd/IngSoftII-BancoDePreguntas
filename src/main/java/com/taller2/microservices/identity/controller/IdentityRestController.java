package com.taller2.microservices.identity.controller;

import com.taller2.microservices.identity.repository.IdentityMicroserviceRepository;
import com.taller2.microservices.dto.ApiErrorDTO;
import com.taller2.microservices.identity.dto.LoginRequestDTO;
import com.taller2.microservices.identity.dto.LoginResponseDTO;
import com.taller2.microservices.identity.dto.RegisterRequestDTO;
import com.taller2.microservices.identity.dto.RegisterResponseDTO;
import com.taller2.microservices.identity.dto.ReviewerResponseDTO;
import com.taller2.microservices.identity.dto.UpdateUserRequestDTO;
import com.taller2.microservices.identity.dto.UserResponseDTO;
import com.taller2.negocio.model.EstadoUsuario;
import com.taller2.negocio.model.Rol;
import com.taller2.negocio.model.Usuario;
import com.taller2.seguridad.Argon2PasswordHasher;
import com.taller2.seguridad.PasswordHasher;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Optional;

@RestController
@RequestMapping("/api/auth")
@Tag(name = "Contexto: Gestión de Usuarios (Identity & Access)", description = "Microservicio para autenticación, roles y gestión de usuarios")
@CrossOrigin(origins = "*")
public class IdentityRestController {

    private final IdentityMicroserviceRepository repository;
    private final PasswordHasher passwordHasher = new Argon2PasswordHasher();

    public IdentityRestController(IdentityMicroserviceRepository repository) {
        this.repository = repository;
    }

    @PostMapping("/login")
    @Operation(summary = "Autenticación de usuario", description = "Valida credenciales y retorna datos de usuario y rol")
    public ResponseEntity<?> login(@RequestBody LoginRequestDTO req) {
        Optional<Usuario> opt = repository.findByLogin(req.correo());
        if (opt.isEmpty()) {
            return ResponseEntity.status(401).body(new ApiErrorDTO("Credenciales incorrectas"));
        }
        Usuario u = opt.get();
        if (u.getEstado() != EstadoUsuario.ACTIVO || !passwordMatches(req.password(), u.getPasswordHash())) {
            return ResponseEntity.status(401).body(new ApiErrorDTO("Credenciales incorrectas"));
        }
        return ResponseEntity.ok(new LoginResponseDTO(
                u.getId(), u.getNombreCompleto(), u.getLogin(), u.getRol().name(),
                "jwt-mock-token-" + u.getId()
        ));
    }

    @PostMapping("/register")
    @Operation(summary = "Registro de usuario", description = "Registra un nuevo autor, revisor o administrador")
    public ResponseEntity<?> register(@RequestBody RegisterRequestDTO req) {
        if (repository.findByLogin(req.correo()).isPresent()) {
            return ResponseEntity.badRequest().body(new ApiErrorDTO("El correo ya está registrado"));
        }
        if (req.rol() == null || req.password() == null || req.password().isBlank()) {
            return ResponseEntity.badRequest().body(new ApiErrorDTO("Nombre, correo, contraseña y rol son obligatorios"));
        }
        Rol rolEnum;
        try {
            rolEnum = Rol.valueOf(req.rol().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(new ApiErrorDTO("El rol indicado no es válido"));
        }

        EstadoUsuario userState;
        try {
            userState = req.estado() == null || req.estado().isBlank()
                    ? EstadoUsuario.ACTIVO
                    : EstadoUsuario.valueOf(req.estado().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(new ApiErrorDTO("El estado indicado no es válido"));
        }
        Usuario u = new Usuario(req.correo(), req.nombre(), rolEnum, userState, req.password());
        Usuario guardado = repository.save(u);
        return ResponseEntity.ok(new RegisterResponseDTO(
                guardado.getId(), guardado.getNombreCompleto(), guardado.getLogin(), guardado.getRol().name()
        ));
    }

    @GetMapping("/users/reviewers")
    @Operation(summary = "Listar revisores disponibles (HU4)", description = "Retorna los docentes con rol REVISOR para ser asignados por el Administrador")
    public ResponseEntity<List<ReviewerResponseDTO>> getReviewers() {
        List<Usuario> revisores = repository.findByRol(Rol.REVISOR);
        List<ReviewerResponseDTO> resp = revisores.stream()
                .map(reviewer -> new ReviewerResponseDTO(
                        reviewer.getId(), reviewer.getNombreCompleto(), reviewer.getLogin()
                ))
                .toList();
        return ResponseEntity.ok(resp);
    }

    @GetMapping("/users")
    @Operation(summary = "Listar todos los usuarios", description = "Lista usuarios registrados en identity.db")
    public ResponseEntity<List<UserResponseDTO>> getAllUsers() {
        List<UserResponseDTO> users = repository.findAll().stream()
                .map(user -> new UserResponseDTO(
                        user.getId(), user.getLogin(), user.getNombreCompleto(),
                        user.getRol().name(), user.getEstado().name()
                ))
                .toList();
        return ResponseEntity.ok(users);
    }

    @PutMapping("/users/{id}")
    @Operation(summary = "Actualizar usuario")
    public ResponseEntity<?> updateUser(@PathVariable int id, @RequestBody UpdateUserRequestDTO request) {
        if (request.nombre() == null || request.nombre().isBlank()
                || request.rol() == null || request.estado() == null) {
            return ResponseEntity.badRequest().body(new ApiErrorDTO("Nombre, rol y estado son obligatorios"));
        }
        try {
            repository.update(id, request.nombre(), Rol.valueOf(request.rol()),
                    EstadoUsuario.valueOf(request.estado()));
            return repository.findById(id)
                    .<ResponseEntity<?>>map(user -> ResponseEntity.ok(new UserResponseDTO(
                            user.getId(), user.getLogin(), user.getNombreCompleto(),
                            user.getRol().name(), user.getEstado().name()
                    )))
                    .orElseGet(() -> ResponseEntity.notFound().build());
        } catch (IllegalArgumentException exception) {
            return ResponseEntity.badRequest().body(new ApiErrorDTO("El rol o estado no es válido"));
        }
    }

    @DeleteMapping("/users/{id}")
    @Operation(summary = "Eliminar usuario")
    public ResponseEntity<Void> deleteUser(@PathVariable int id) {
        if (repository.findById(id).isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        repository.delete(id);
        return ResponseEntity.noContent().build();
    }

    private boolean passwordMatches(String supplied, String stored) {
        if (supplied == null || stored == null) {
            return false;
        }
        if (stored.startsWith("$argon2")) {
            return passwordHasher.verificar(supplied, stored);
        }
        return stored.equals(supplied);
    }
}
