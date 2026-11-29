package com.taller2.persistencia.repository;

import java.util.List;
import java.util.Optional;

import com.taller2.negocio.model.EstadoUsuario;
import com.taller2.negocio.model.Rol;
import com.taller2.negocio.model.Usuario;

public interface UsuarioRepository {

    void guardar(Usuario usuario);

    Optional<Usuario> buscarPorLogin(String login);

    List<Usuario> listarTodos();

    default List<Usuario> listarRevisores() {
        return listarTodos().stream()
                .filter(usuario -> usuario.getRol() == Rol.REVISOR)
                .filter(usuario -> usuario.getEstado() == EstadoUsuario.ACTIVO)
                .toList();
    }

    boolean existePorLogin(String login);

    void actualizar(Usuario usuario);

    void eliminar(int id);
}