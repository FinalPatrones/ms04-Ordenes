package co.edu.udistrital.accionesud.ordenes.repositorio;

import co.edu.udistrital.accionesud.ordenes.dominio.Orden;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrdenRepositorio extends JpaRepository<Orden, UUID> {
}
