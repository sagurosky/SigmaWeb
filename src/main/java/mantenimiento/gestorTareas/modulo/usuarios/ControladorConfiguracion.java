package mantenimiento.gestorTareas.modulo.usuarios;

import lombok.extern.slf4j.Slf4j;
import mantenimiento.gestorTareas.infraestructura.multitenant.Tenant;
import mantenimiento.gestorTareas.infraestructura.multitenant.TenantContext;
import mantenimiento.gestorTareas.infraestructura.multitenant.TenantDao;
import mantenimiento.gestorTareas.infraestructura.util.ArchivoExterno;
import mantenimiento.gestorTareas.modulo.equipos.ActivoService;
import mantenimiento.gestorTareas.modulo.tecnicos.Tecnico;
import mantenimiento.gestorTareas.modulo.tecnicos.TecnicoService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.stream.Collectors;

@Controller
@Slf4j
public class ControladorConfiguracion {

    @Autowired
    private TenantDao tenantDao;

    @Autowired
    private TecnicoService tecnicoService;

    @Autowired
    private ActivoService activoService;

    @GetMapping("/configuraciones")
    public String mostrarConfiguraciones(Model model) {
        Long tenantId = TenantContext.getTenantId();
        Tenant tenant = tenantId != null ? tenantDao.findById(tenantId).orElse(null) : null;

        String inicioStr = "";
        String rangoIndicadores = "1 anio";
        if (tenant != null) {
            if (tenant.getInicioDeActividades() != null) {
                inicioStr = tenant.getInicioDeActividades().format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm"));
            }
            if (tenant.getRangoIndicadores() != null && !tenant.getRangoIndicadores().trim().isEmpty()) {
                rangoIndicadores = tenant.getRangoIndicadores();
            }
        }

        model.addAttribute("tenant", tenant);
        model.addAttribute("inicioDeActividades", inicioStr);
        model.addAttribute("rangoIndicadores", rangoIndicadores);
        model.addAttribute("promedios", java.util.Arrays.asList("1 anio", "6 meses", "3 meses", "1 mes"));

        // Atributos requeridos por plantilla::menu y plantilla::notificaciones
        model.addAttribute("nombresLayouts", ArchivoExterno.nombresLayouts());
        model.addAttribute("habilitarGestionUsuarios", ArchivoExterno.getString("editarUsuarios"));
        model.addAttribute("habilitarEditorLayout", ArchivoExterno.getString("editorLayout"));
        model.addAttribute("cantidadActivosDetenidos", activoService.findByStatus("detenida").size());

        List<Tecnico> tecnicosFiltrados = (tenantId != null
                ? tecnicoService.traerHabilitados(tenantId)
                : tecnicoService.findAllByTenant())
                .stream()
                .filter(t -> t.getUsuario() != null && !t.getUsuario().getRoles().isEmpty()
                        && "ROLE_TECNICO".equals(t.getUsuario().getRoles().get(0).getNombre()))
                .collect(Collectors.toList());
        model.addAttribute("tecnicos", tecnicosFiltrados);

        return "usuarios/configuraciones";
    }

    @PostMapping("/configuraciones")
    public String guardarConfiguraciones(
            @RequestParam(value = "inicioDeActividades", required = false) String inicioDeActividadesStr,
            @RequestParam(value = "rangoIndicadores", required = false) String rangoIndicadores,
            RedirectAttributes redirectAttributes) {
        Long tenantId = TenantContext.getTenantId();
        if (tenantId == null) {
            redirectAttributes.addFlashAttribute("error", "No se pudo identificar la empresa actual.");
            return "redirect:/configuraciones";
        }

        Tenant tenant = tenantDao.findById(tenantId).orElse(null);
        if (tenant == null) {
            redirectAttributes.addFlashAttribute("error", "Empresa no encontrada.");
            return "redirect:/configuraciones";
        }

        try {
            if (inicioDeActividadesStr != null && !inicioDeActividadesStr.trim().isEmpty()) {
                LocalDateTime fecha = LocalDateTime.parse(inicioDeActividadesStr.trim());
                tenant.setInicioDeActividades(fecha);
            } else {
                tenant.setInicioDeActividades(null);
            }
            if (rangoIndicadores != null && !rangoIndicadores.trim().isEmpty()) {
                tenant.setRangoIndicadores(rangoIndicadores.trim());
            }
            tenantDao.save(tenant);
            log.info("Configuraciones actualizadas para tenant {}: inicioDeActividades={}", tenantId, tenant.getInicioDeActividades());
            redirectAttributes.addFlashAttribute("mensaje", "Configuraciones guardadas correctamente.");
        } catch (Exception e) {
            log.error("Error al guardar configuraciones para tenant {}", tenantId, e);
            redirectAttributes.addFlashAttribute("error", "Formato de fecha inválido.");
        }

        return "redirect:/configuraciones";
    }
}
