package mantenimiento.gestorTareas.infraestructura.multitenant;

import lombok.Data;
import javax.persistence.*;
import javax.validation.constraints.NotBlank;
import java.time.LocalDateTime;

@Data
@Entity
@Table(name = "tenant")
public class Tenant {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;   // tenant_id

    @NotBlank
    @Column(name = "empresa", nullable = false)
    private String empresa;   // nombre de la empresa/cliente (no obligatorio único si querés)

    @NotBlank
    @Column(name = "email_contacto", nullable = false, unique = true)
    private String emailContacto; // email de quien registró (usar para validación)

    @Column(name = "fecha_alta")
    private LocalDateTime fechaAlta;

    @Column(name = "inicio_de_actividades")
    private LocalDateTime inicioDeActividades;

    @Column(name = "rango_indicadores")
    private String rangoIndicadores = "1 anio";

    @NotBlank
    @Column(name="nombre", nullable = false)
    private String nombre;
}


