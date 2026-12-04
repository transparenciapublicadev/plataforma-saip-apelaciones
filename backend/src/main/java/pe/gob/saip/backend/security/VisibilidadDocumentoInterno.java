package pe.gob.saip.backend.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import pe.gob.saip.backend.model.entity.Documento;

/** Los borradores y los archivos internos del Tribunal solo se consultan con rol TTAIP o administrador. */
public final class VisibilidadDocumentoInterno {

    private VisibilidadDocumentoInterno() {
    }

    public static boolean visibleEnConsulta(Documento documento) {
        if (documento == null || !documento.reservadoAlTribunal()) {
            return documento != null;
        }
        Authentication autenticacion = SecurityContextHolder.getContext().getAuthentication();
        if (autenticacion == null || !autenticacion.isAuthenticated()) {
            return false;
        }
        return autenticacion.getAuthorities().stream().anyMatch(autoridad ->
                "ROLE_TTAIP".equals(autoridad.getAuthority())
                        || "ROLE_ADMINISTRADOR".equals(autoridad.getAuthority()));
    }
}
