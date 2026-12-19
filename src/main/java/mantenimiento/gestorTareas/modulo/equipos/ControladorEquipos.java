package mantenimiento.gestorTareas.modulo.equipos;

import mantenimiento.gestorTareas.infraestructura.multitenant.Tenant;
import mantenimiento.gestorTareas.infraestructura.multitenant.TenantContext;
import mantenimiento.gestorTareas.infraestructura.util.ArchivoExterno;
import mantenimiento.gestorTareas.infraestructura.util.Convertidor;
import mantenimiento.gestorTareas.infraestructura.util.TiempoUtils;
import mantenimiento.gestorTareas.modulo.tareas.Servicio;
import mantenimiento.gestorTareas.modulo.tareas.Tarea;
import mantenimiento.gestorTareas.modulo.tareas.TareaService;
import mantenimiento.gestorTareas.modulo.tecnicos.Tecnico;
import mantenimiento.gestorTareas.modulo.tecnicos.TecnicoService;
import mantenimiento.gestorTareas.modulo.usuarios.RolDao;
import mantenimiento.gestorTareas.modulo.usuarios.UsuarioDao;
import mantenimiento.gestorTareas.modulo.usuarios.UsuarioService;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.*;
import java.util.stream.Collectors;
import javax.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.repository.query.Param;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.Errors;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;

@Controller
@Slf4j
public class ControladorEquipos {

    @Autowired
    Servicio servicio;
    @Autowired
    UsuarioService usuarioService;
    @Autowired
    UsuarioDao usuarioDao;
    @Autowired
    RolDao rolDao;
    @Autowired
    ActivoService activoService;
    @Autowired
    TareaService tareaService;
    @Autowired
    TecnicoService tecnicoService;
    @Autowired
    ActivoDao activo;
    @Autowired
    PreventivoService preventivoService;
    @Autowired
    AsignacionPreventivoDao asignacionPreventivoService;
    @Autowired
    mantenimiento.gestorTareas.infraestructura.multitenant.TenantDao tenantDao;
    // dejo ejemplo paravolver a armar plantilla cuando sea necesario
    // @GetMapping("/aplicadoresDeAdhesivo")
    // public String aplicadoresDeAdhesivo(Model model) {
    // Activo activo = activoService.findByName("aplicadores de adhesivo");
    //
    // cargarModel(model, activo);
    //
    // return "equipos/activo";
    // }

    // planta 3
    @GetMapping("/activo/{nombre}")
    public String activo(Model model, @PathVariable String nombre) throws IOException {
        Activo activo = activoService.findByName(nombre);
        // log.info("#### "+activo!=null?activo.getNombre():"nada");
        cargarModel(model, activo);
        model.addAttribute("nombresLayouts", ArchivoExterno.nombresLayouts());
        return "equipos/activo";
    }

    // endpoint usado para volver a la pagina del activo desde crear tarea
    @GetMapping("/activoReturn/{id}")
    public String activoVolver(Model model, Tarea tarea, Activo activoRequest) {

        Activo activoSeleccionado = activo.findById(activoRequest.getId()).orElse(null);
        String url = Convertidor.aCamelCase(activoSeleccionado.getNombre());

        // me aseguro que el primer caracter sea minuscula sino falla
        char primerCaracterMinuscula = Character.toLowerCase(url.charAt(0));
        url = url.substring(1);
        url = primerCaracterMinuscula + url;

        return "redirect:/activo/" + url;
    }

    @PostMapping("/cambiarEstado/{id}")
    public String cambiarEstado(Model model, Activo activoRequest) {
        Activo activoSeleccionado = activo.findById(activoRequest.getId()).orElse(null);
        activoSeleccionado.setEstado(activoRequest.getEstado());
        activoService.save(activoSeleccionado);

        String url = Convertidor.aCamelCase(activoSeleccionado.getNombre());

        // me aseguro que el primer caracter sea minuscula sino falla
        char primerCaracterMinuscula = Character.toLowerCase(url.charAt(0));
        url = url.substring(1);
        url = primerCaracterMinuscula + url;

        return "redirect:/activo/" + url;
    }

    @PostMapping("/cambiarPromedioMovil/{id}")
    public String cambiarPromedioMovil(Model model, Activo activoRequest) {
        Activo activoSeleccionado = activo.findById(activoRequest.getId()).orElse(null);
        activoSeleccionado.setPromedioMovil(activoRequest.getPromedioMovil());
        activo.save(activoSeleccionado);

        String url = Convertidor.aCamelCase(activoSeleccionado.getNombre());

        // me aseguro que el primer caracter sea minuscula sino falla
        char primerCaracterMinuscula = Character.toLowerCase(url.charAt(0));
        url = url.substring(1);
        url = primerCaracterMinuscula + url;

        return "redirect:/activo/" + url;
    }

    @PostMapping("/ponerADisponibilidad/{id}")
    public String ponerADisponibilidad(Model model, Activo activoRequest) {
        Activo activoSeleccionado = activo.findById(activoRequest.getId()).orElse(null);
        if (activoSeleccionado != null) {
            LocalDateTime ahora = TiempoUtils.ahora();
            LocalDateTime desde = activoRequest.getDisponibilidadDesde();
            LocalDateTime hasta = activoRequest.getDisponibilidadHasta();

            if (desde == null) {
                desde = ahora;
            }

            activoSeleccionado.setDisponibilidadDesde(desde);
            activoSeleccionado.setDisponibilidadHasta(hasta);

            // Si la fecha de inicio es igual o anterior al momento actual, se activa
            // inmediatamente
            if (!desde.isAfter(ahora)) {
                activoSeleccionado.setEstado("disponible");

                // genero una tarea con estado "disponible" para los cálculos de indicadores
                Tarea tarea = new Tarea();
                tarea.setActivo(activoSeleccionado);
                tarea.setEstado("disponible");
                tarea.setMomentoDetencion(desde);
                tarea.setMomentoLiberacion(hasta);
                if (activoSeleccionado.getTenant() != null) {
                    tarea.setTenant(activoSeleccionado.getTenant());
                }

                tareaService.save(tarea);
            } else {
                // Si es futura, permanece en estado "operativa" hasta que el
                // DisponibilidadScheduler la active
                activoSeleccionado.setEstado("operativa");
            }

            activoService.save(activoSeleccionado);
        }

        String url = Convertidor.aCamelCase(activoSeleccionado != null ? activoSeleccionado.getNombre() : "");

        // me aseguro que el primer caracter sea minuscula sino falla
        if (!url.isEmpty()) {
            char primerCaracterMinuscula = Character.toLowerCase(url.charAt(0));
            url = primerCaracterMinuscula + url.substring(1);
        }

        return "redirect:/activo/" + url;
    }

    @PostMapping("/cancelarDisponibilidad/{id}")
    public String cancelarDisponibilidad(Model model, Activo activoRequest) {
        Activo activoSeleccionado = activo.findById(activoRequest.getId()).orElse(null);
        if (activoSeleccionado != null) {
            List<Tarea> tareasDisponibles = tareaService.traerDisponiblePorActivo(activoSeleccionado,
                    TenantContext.getTenantId());
            if (tareasDisponibles != null && !tareasDisponibles.isEmpty()) {
                Tarea tarea = tareasDisponibles.get(0);
                tarea.setEstado("finDisponible");
                tarea.setMomentoLiberacion(TiempoUtils.ahora());
                tareaService.save(tarea);
            }

            // Reset only the start of availability; keep end date for future scheduling
            activoSeleccionado.setEstado("operativa");

            activoSeleccionado.setDisponibilidadDesde(null);
            // Also clear the end date to fully cancel the availability window
            activoSeleccionado.setDisponibilidadHasta(null);
            activoService.save(activoSeleccionado);
        }

        String url = Convertidor.aCamelCase(activoSeleccionado != null ? activoSeleccionado.getNombre() : "");

        // me aseguro que el primer caracter sea minuscula sino falla
        if (!url.isEmpty()) {
            char primerCaracterMinuscula = Character.toLowerCase(url.charAt(0));
            url = primerCaracterMinuscula + url.substring(1);
        }

        return "redirect:/activo/" + url;
    }


    @PostMapping("/notificarDetencionCondicionada/{id}")
    public String notificarDetencionCondicionada(Model model, Activo activoRequest) {
        Activo activoSeleccionado = activo.findById(activoRequest.getId()).orElse(null);
        if (activoSeleccionado != null) {
            List<Tarea> tareasNoCerradas = tareaService.traerNoCerradaPorActivo(activoSeleccionado,
                    TenantContext.getTenantId());
            if (tareasNoCerradas != null && !tareasNoCerradas.isEmpty()) {
                Tarea tarea = tareasNoCerradas.get(0);
                tarea.setAfectaProduccion("si");
                tarea.setMomentoDetencion(TiempoUtils.ahora());
                Authentication aut = SecurityContextHolder.getContext().getAuthentication();
                if (aut != null && aut.getName() != null) {
                    tarea.setSolicita(aut.getName());
                }
                tareaService.save(tarea);
            }

            activoSeleccionado.setEstado("detenida");
            activoSeleccionado.setMomentoDetencion(TiempoUtils.ahora());
            activoService.save(activoSeleccionado);
        }

        String url = Convertidor.aCamelCase(activoSeleccionado != null ? activoSeleccionado.getNombre() : "");

        // me aseguro que el primer caracter sea minuscula sino falla
        if (!url.isEmpty()) {
            char primerCaracterMinuscula = Character.toLowerCase(url.charAt(0));
            url = primerCaracterMinuscula + url.substring(1);
        }

        return "redirect:/activo/" + url;
    }

    @PostMapping("/cancelarDetencion/{id}")
    public String cancelarDetencion(Model model, @PathVariable Long id) {
        Activo activoSeleccionado = activo.findById(id).orElse(null);
        if (activoSeleccionado != null) {
            Authentication aut = SecurityContextHolder.getContext().getAuthentication();
            String usuarioActual = (aut != null) ? aut.getName() : "";
            boolean esAdmin = (aut != null)
                    && aut.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));

            List<Tarea> tareasNoCerradas = tareaService.traerNoCerradaPorActivo(activoSeleccionado,
                    TenantContext.getTenantId());
            boolean puedeCancelar = esAdmin;

            if (tareasNoCerradas != null && !tareasNoCerradas.isEmpty()) {
                for (Tarea tarea : tareasNoCerradas) {
                    if (esAdmin
                            || (tarea.getSolicita() != null && tarea.getSolicita().equalsIgnoreCase(usuarioActual))) {
                        puedeCancelar = true;
                        tarea.setEstado("cancelado");
                        tarea.setMomentoLiberacion(TiempoUtils.ahora());
                        tareaService.save(tarea);
                    }
                }
            }

            if (puedeCancelar) {
                activoSeleccionado.setEstado("operativa");
                activoSeleccionado.setMomentoDetencion(null);
                // Si la ventana de disponibilidad programada ya comenzó, activarla inmediatamente
                LocalDateTime ahora = TiempoUtils.ahora();
                LocalDateTime disponibilidadDesde = activoSeleccionado.getDisponibilidadDesde();
                LocalDateTime disponibilidadHasta = activoSeleccionado.getDisponibilidadHasta();
                if (disponibilidadDesde != null && !disponibilidadDesde.isAfter(ahora)
                        && (disponibilidadHasta == null || disponibilidadHasta.isAfter(ahora))) {
                    // No hay más tareas abiertas (acabamos de cancelar la única)
                    activoSeleccionado.setEstado("disponible");
                    // No limpiamos las fechas: el Scheduler las necesita para
                    // saber cuándo finaliza la ventana y volver a "operativa"
                }
                activoService.save(activoSeleccionado);
            }
        }

        String url = Convertidor.aCamelCase(activoSeleccionado != null ? activoSeleccionado.getNombre() : "");

        if (!url.isEmpty()) {
            char primerCaracterMinuscula = Character.toLowerCase(url.charAt(0));
            url = primerCaracterMinuscula + url.substring(1);
        }

        return "redirect:/activo/" + url;
    }

    private void cargarModel(Model model, Activo activo) throws IOException {

        model.addAttribute("activo", activo);
        List<Tecnico> tecnicos = tecnicoService.traerPorTareaEnActivo(activo, TenantContext.getTenantId());
        model.addAttribute("tecnicosAsignar", tecnicos);
        List<Tarea> tareas = servicio.listar();
        Integer cantidadMecanicas = 0;
        Integer cantidadElectronicas = 0;
        Integer cantidadNeumaticas = 0;
        Integer cantidadHidraulicas = 0;
        Integer cantidadProgramacion = 0;

        for (Tarea tarea : tareas) {
            if (tarea.getCategoriaTecnica() != null) {
                if (tarea.getCategoriaTecnica().equals("mecánica")) {
                    cantidadMecanicas++;
                }
                if (tarea.getCategoriaTecnica().equals("hidráulica")) {
                    cantidadHidraulicas++;
                }
                if (tarea.getCategoriaTecnica().equals("neumática")) {
                    cantidadNeumaticas++;
                }
                if (tarea.getCategoriaTecnica().equals("electrónica")) {
                    cantidadElectronicas++;
                }
                if (tarea.getCategoriaTecnica().equals("programación")) {
                    cantidadProgramacion++;
                }
            }
        }
        model.addAttribute("cantidadMecanicas", cantidadMecanicas);
        model.addAttribute("cantidadHidraulicas", cantidadHidraulicas);
        model.addAttribute("cantidadNeumaticas", cantidadNeumaticas);
        model.addAttribute("cantidadElectronicas", cantidadElectronicas);
        model.addAttribute("cantidadProgramacion", cantidadProgramacion);
        model.addAttribute("linkFoto", "/inicio/recursos/imagenes/" + activo.getNombreCamelCase().replace(" ", "")
                + "Tenant" + TenantContext.getTenantId() + ".jpg");

        // indicadores
        // mtbf = promedio de minutos en funcionamiento entre fallas,
        // mttr= promedio de minutos de parada
        Double auxCalculoMtbf = 0.0;
        Double auxCalculoMttr = 0.0;
        Double auxCalculoDisponibilidad = 0.0;
        Double auxCalculoEficiancia = 0.0;
        Double totalMinutos = 0.0;

        // lógica para llevar los ultimos 12 meses anteriores al mes actual para
        // graficar los minutos de detencion de cada mes
        LocalDate fechaActual = LocalDate.now();

        // aca es donde tengo que determinar el tipo de calculo, si es promedio movil
        // por dias o detenciones, si es de acuerdo al ultimo periodo....
        // una vez definido traigo las tareas correspondientes, hay que programarlo en
        // los Dao.

        // promedioMovil mes, 3 meses, 6 meses, 1 año. ver como configurarlo, lo
        // hardcodeo a un año
        String haceUnAnio = TiempoUtils.haceAnios(1).toString();
        String hoy = TiempoUtils.ahora().toString();
        List<Tarea> tareasUltimoAnio = tareaService.traerCerradasPorActivoEnRangoDeFecha(activo, haceUnAnio, hoy,
                TenantContext.getTenantId());

        Map<String, Long> minutosMes = new LinkedHashMap<>();

        // Obtener los últimos 12 meses en orden inverso
        Long minutosDetencion = 0L;
        for (int i = 11; i >= 0; i--) {
            LocalDateTime mesAnterior = fechaActual.minusMonths(i).atStartOfDay().withDayOfMonth(1);

            LocalDateTime finMesAnterior = mesAnterior.withDayOfMonth(mesAnterior.toLocalDate().lengthOfMonth())
                    .withHour(23)
                    .withMinute(59)
                    .withSecond(59);

            for (Tarea tarea : tareasUltimoAnio) {
                if (tarea.getMomentoDetencion() != null && tarea.getMomentoLiberacion() != null
                        && tarea.getMomentoDetencion().isAfter(mesAnterior)
                        && tarea.getMomentoDetencion().isBefore(finMesAnterior)) {
                    minutosDetencion += Duration.between(tarea.getMomentoDetencion(), tarea.getMomentoLiberacion())
                            .toMinutes();
                }
            }

            String nombreMes = mesAnterior.getMonth().getDisplayName(TextStyle.FULL, new Locale("es", "ES"));

            minutosMes.put(nombreMes, minutosDetencion);
            minutosDetencion = 0L;

        }
        model.addAttribute("minutosMes", minutosMes);

        String rangoIndicadores = null;
        LocalDateTime inicioDeActividades = null;
        if (TenantContext.getTenantId() != null) {
            var tenantOpt = tenantDao.findById(TenantContext.getTenantId());
            if (tenantOpt.isPresent()) {
                rangoIndicadores = tenantOpt.get().getRangoIndicadores();
                inicioDeActividades = tenantOpt.get().getInicioDeActividades();
            }
        }
        if (rangoIndicadores == null || rangoIndicadores.trim().isEmpty()) {
            rangoIndicadores = "1 anio";
        }
        model.addAttribute("rangoIndicadores", rangoIndicadores);

        LocalDateTime desde = TiempoUtils.haceAnios(1);
        switch (rangoIndicadores) {
            case "1 anio":
                desde = TiempoUtils.haceAnios(1);
                break;
            case "6 meses":
                desde = TiempoUtils.ahora().minusMonths(6);
                break;
            case "3 meses":
                desde = TiempoUtils.ahora().minusMonths(3);
                break;
            case "1 mes":
                desde = TiempoUtils.ahora().minusMonths(1);
                break;
        }

        // para que calcule bien los indicadores al principio le pongo la fecha de
        // inicio de actividades
        // sino toma todo lo anterior como maquina operativa
        if (inicioDeActividades == null) {
            inicioDeActividades = ArchivoExterno.getDateTime("inicioDeActividades");
        }
        log.info("inicio de actividades: " + inicioDeActividades);
        if (inicioDeActividades != null) {
            if (desde.isBefore(inicioDeActividades))
                desde = inicioDeActividades;
        }

        Map<String, Object> resultado = tareaService.calcularIndicadores(desde, TiempoUtils.ahora(), activo,
                TenantContext.getTenantId());
        // for (Map.Entry<String, Object> entry : resultado.entrySet()) {
        // System.out.println("Clave: " + entry.getKey() + ", Valor: " +
        // entry.getValue());
        // }
        BigDecimal mttrBD = (BigDecimal) resultado.get("mttr");
        BigDecimal mtbfBD = (BigDecimal) resultado.get("mtbf");

        Double mttr = mttrBD != null ? mttrBD.doubleValue() : 0.0;
        Double mtbf = mtbfBD != null ? mtbfBD.doubleValue() : 0.0;

        String mtbfFormateado = String.format("%.2f", mtbf);
        model.addAttribute("mtbf", mtbfFormateado);

        String mttrFormateado = String.format("%.2f", mttr);
        model.addAttribute("mttr", mttrFormateado);

        Double disponibilidad = 0.0;
        if (mtbf + mttr > 0.0) {
            disponibilidad = (mtbf / (mtbf + mttr)) * 100.0;
        }
        String disponibilidadFormateado = String.format("%.2f", disponibilidad);
        model.addAttribute("disponibilidad", disponibilidadFormateado);

        // confiabilidad: e elevado a (-t/mtbf) resultado multiplicado por 100 para
        // tenerlo en porcentaje
        // voy a usar t=43200 que son los minutos en 30 dias
        // la linea de abajo lo resolvería, considerar si mtbf es 0 para evitar error
        // Math.exp(-t / MTBF)

        Double confiabilidad = 0.0;
        if (mtbf > 0.0) {
            confiabilidad = Math.exp(-1440.0 / mtbf) * 100.0;
            // log.info("confiabilidad: " + confiabilidad);
        }
        String confiabilidadFormateado = String.format("%.2f", confiabilidad);
        model.addAttribute("confiabilidad", confiabilidadFormateado);

        model.addAttribute("estados", Arrays.asList("detenida", "operativa", "disponible", "operativa condicionada"));

        var tareasActivo = tareaService.traerNoCerradaPorActivo(activo, TenantContext.getTenantId());
        var tareaActivo = (tareasActivo.size() > 0) ? tareasActivo.get(0) : null;
        model.addAttribute("tarea", tareaActivo);

        Authentication aut = SecurityContextHolder.getContext().getAuthentication();
        String usuarioActual = (aut != null) ? aut.getName() : "";
        boolean esAdmin = (aut != null)
                && aut.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));
        boolean puedeCancelarDetencion = esAdmin || (tareaActivo != null && tareaActivo.getSolicita() != null
                && tareaActivo.getSolicita().equalsIgnoreCase(usuarioActual));
        model.addAttribute("puedeCancelarDetencion", puedeCancelarDetencion);

        List<Tecnico> todosLosTecnicos = tecnicoService.findAllByTenant();
        model.addAttribute("todosLosTecnicos", todosLosTecnicos);

        // Mapa de técnicos ocupados en otras tareas ("enProceso" o "abierto")
        Map<Long, Boolean> tecnicosOcupados = new HashMap<>();
        Map<Long, String> tecnicosDetalleTareas = new HashMap<>();
        for (Tecnico t : todosLosTecnicos) {
            if (t.getAsignaciones() != null) {
                List<String> enProcesoItems = new ArrayList<>();
                List<String> enEsperaItems = new ArrayList<>();

                for (var asig : t.getAsignaciones()) {
                    if (asig.getTarea() == null) continue;
                    String estadoTarea = asig.getTarea().getEstado();
                    boolean esOtraTarea = (tareaActivo == null || !asig.getTarea().getId().equals(tareaActivo.getId()));
                    if (!esOtraTarea) continue;

                    String nombreActivo = (asig.getTarea().getActivo() != null && asig.getTarea().getActivo().getNombre() != null)
                            ? asig.getTarea().getActivo().getNombre()
                            : "Otra tarea";

                    if ("enProceso".equalsIgnoreCase(estadoTarea) && enProcesoItems.isEmpty()) {
                        enProcesoItems.add("<div class='mb-1'><span class='badge badge-warning text-dark mr-1'>Trabajando</span> <strong>" + nombreActivo + "</strong></div>");
                    } else if ("enProceso".equalsIgnoreCase(estadoTarea) || "abierto".equalsIgnoreCase(estadoTarea)) {
                        enEsperaItems.add("<div class='mb-1 text-muted'><span class='badge badge-secondary mr-1'>Requerido</span> " + nombreActivo + "</div>");
                    }
                }

                if (!enProcesoItems.isEmpty() || !enEsperaItems.isEmpty()) {
                    // Ocupado si está trabajando actualmente en otra tarea (o requerido en otras)
                    tecnicosOcupados.put(t.getId(), !enProcesoItems.isEmpty());
                    StringBuilder sb = new StringBuilder();
                    enProcesoItems.forEach(sb::append);
                    enEsperaItems.forEach(sb::append);
                    tecnicosDetalleTareas.put(t.getId(), sb.toString());
                }
            }
        }
        model.addAttribute("tecnicosOcupados", tecnicosOcupados);
        model.addAttribute("tecnicosDetalleTareas", tecnicosDetalleTareas);
        model.addAttribute("cantidadActivosDetenidos", activoService.findByStatus("detenida").size());
        model.addAttribute("promedios", Arrays.asList("1 anio", "6 meses", "3 meses", "1 mes"));

        // if(tareasIndicadores.size()>1)
        model.addAttribute("pocosDatos", false);
        // else
        model.addAttribute("pocosDatos", true);

        Path carpeta = Path.of(ArchivoExterno.getLayoutPath());
        if (!Files.exists(carpeta)) {
            try {
                Files.createDirectories(carpeta);
            } catch (IOException e) {
                // Manejar error si ocurre al crear la carpeta
            }
        }

        List<String> nombresLayouts = Files.list(carpeta)
                .filter(p -> p.toString().endsWith(".svg"))
                .sorted(Comparator.comparingLong(p -> p.toFile().lastModified()))
                .map(p -> p.getFileName().toString())
                .collect(Collectors.toList());
        model.addAttribute("nombresLayouts", nombresLayouts);

        // DMS para el menú
        List<Tecnico> tecnicosFiltrados = tecnicoService.traerHabilitados(TenantContext.getTenantId()).stream()
                .filter(t -> t.getUsuario().getRoles().get(0).getNombre().equals("ROLE_TECNICO"))
                .collect(Collectors.toList());
        model.addAttribute("tecnicos", tecnicosFiltrados);

        model.addAttribute("habilitarGestionUsuarios", ArchivoExterno.getString("editarUsuarios"));
        model.addAttribute("habilitarEditorLayout", ArchivoExterno.getString("editorLayout"));
        model.addAttribute("tiempoRefresco", ArchivoExterno.getString("tiempoRefresco"));

    }

}
