package com.corporativoTI.SistemaInteligenteTI.incidents.service;

import com.corporativoTI.SistemaInteligenteTI.ai.client.AiClient;
import com.corporativoTI.SistemaInteligenteTI.ai.dto.AiCatalog;
import com.corporativoTI.SistemaInteligenteTI.ai.dto.ClassificationRequest;
import com.corporativoTI.SistemaInteligenteTI.ai.dto.ClassificationResponse;
import com.corporativoTI.SistemaInteligenteTI.ai.dto.EmbeddingRequest;
import com.corporativoTI.SistemaInteligenteTI.ai.dto.EmbeddingResponse;
import com.corporativoTI.SistemaInteligenteTI.ai.model.AiResult;
import com.corporativoTI.SistemaInteligenteTI.audit.model.IncidentEventAction;
import com.corporativoTI.SistemaInteligenteTI.audit.service.AuditService;
import com.corporativoTI.SistemaInteligenteTI.catalog.model.Area;
import com.corporativoTI.SistemaInteligenteTI.catalog.model.IncidentType;
import com.corporativoTI.SistemaInteligenteTI.catalog.model.Priority;
import com.corporativoTI.SistemaInteligenteTI.incidents.dto.AssignIncidentRequest;
import com.corporativoTI.SistemaInteligenteTI.incidents.dto.ClassificationFilter;
import com.corporativoTI.SistemaInteligenteTI.incidents.dto.ClassifyIncidentRequest;
import com.corporativoTI.SistemaInteligenteTI.incidents.dto.CloseIncidentRequest;
import com.corporativoTI.SistemaInteligenteTI.incidents.dto.CreateIncidentRequest;
import com.corporativoTI.SistemaInteligenteTI.incidents.dto.IncidentDetailResponse;
import com.corporativoTI.SistemaInteligenteTI.incidents.dto.IncidentListFilter;
import com.corporativoTI.SistemaInteligenteTI.incidents.dto.IncidentListResponse;
import com.corporativoTI.SistemaInteligenteTI.incidents.dto.IncidentRegistrationResponse;
import com.corporativoTI.SistemaInteligenteTI.incidents.dto.IncidentResponse;
import com.corporativoTI.SistemaInteligenteTI.incidents.dto.IncidentRetryResponse;
import com.corporativoTI.SistemaInteligenteTI.incidents.dto.IncidentView;
import com.corporativoTI.SistemaInteligenteTI.incidents.dto.ResolveIncidentRequest;
import com.corporativoTI.SistemaInteligenteTI.incidents.exception.ClassificationNotPendingException;
import com.corporativoTI.SistemaInteligenteTI.incidents.exception.IncidentClosedException;
import com.corporativoTI.SistemaInteligenteTI.incidents.exception.IncidentNotFoundException;
import com.corporativoTI.SistemaInteligenteTI.incidents.exception.IncidentNotResolvedException;
import com.corporativoTI.SistemaInteligenteTI.incidents.exception.InvalidCatalogValueException;
import com.corporativoTI.SistemaInteligenteTI.incidents.exception.InvalidPageParameterException;
import com.corporativoTI.SistemaInteligenteTI.incidents.exception.InvalidTechnicianException;
import com.corporativoTI.SistemaInteligenteTI.incidents.exception.SolutionAlreadyDecidedException;
import com.corporativoTI.SistemaInteligenteTI.incidents.model.ClassificationStatus;
import com.corporativoTI.SistemaInteligenteTI.incidents.model.PendingReason;
import com.corporativoTI.SistemaInteligenteTI.incidents.model.ClosureReason;
import com.corporativoTI.SistemaInteligenteTI.incidents.model.Incident;
import com.corporativoTI.SistemaInteligenteTI.incidents.model.IncidentAction;
import com.corporativoTI.SistemaInteligenteTI.incidents.model.IncidentStateMachine;
import com.corporativoTI.SistemaInteligenteTI.incidents.model.IncidentStatus;
import com.corporativoTI.SistemaInteligenteTI.incidents.repository.IncidentRepository;
import com.corporativoTI.SistemaInteligenteTI.incidents.repository.IncidentSpecifications;
import com.corporativoTI.SistemaInteligenteTI.users.exception.MissingFieldException;
import com.corporativoTI.SistemaInteligenteTI.users.exception.RoleNotAllowedException;
import com.corporativoTI.SistemaInteligenteTI.users.model.Role;
import com.corporativoTI.SistemaInteligenteTI.users.model.User;
import com.corporativoTI.SistemaInteligenteTI.users.repository.UserRepository;
import com.corporativoTI.SistemaInteligenteTI.users.service.RoleGuard;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Casos de uso sobre incidentes: registro (RF-3) y listado según el usuario activo (RF-8) detalle (RF-9) y clasificación manual (RF-6). */
@Service
@RequiredArgsConstructor
public class IncidentService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final String INSUFFICIENT_INFORMATION_CODE = "INSUFFICIENT_INFORMATION";

    /** Orden fijo del listado; el id desempata para que la paginación sea estable (RF-8). */
    private static final Sort LIST_ORDER = Sort.by(Sort.Direction.DESC, "createdAt", "id");

    private final IncidentRepository incidentRepository;
    private final UserRepository userRepository;
    private final IncidentStateMachine stateMachine;
    private final RoleGuard roleGuard;
    private final AuditService auditService;
    private final AiClient aiClient;
    private final Clock clock;

    /**
     * Registra un incidente en estado Registrado y lo clasifica con la IA en el mismo registro
     * (RF-3, RF-4). Si la IA no contesta en 10 s, falla o responde algo fuera del catálogo, el
     * incidente se guarda igualmente como pendiente de clasificación (D1, D11).
     */
    @Transactional
    public IncidentRegistrationResponse registerIncident(User activeUser, CreateIncidentRequest request) {
        roleGuard.requireSupervisor(activeUser);
        String title = requireText(request.title(), "title");
        String description = requireText(request.description(), "description");

        Incident incident = new Incident();
        incident.setTitle(title);
        incident.setDescription(description);
        incident.setStatus(IncidentStatus.REGISTERED);
        incident.setClassificationStatus(ClassificationStatus.PENDING);
        incident.setCreatedBy(activeUser);
        incident.setCreatedAt(Instant.now());
        Incident saved = incidentRepository.save(incident);
        auditService.record(saved.getId(), IncidentEventAction.CREATED, activeUser);
        PendingReason pendingReason = classifyWithAiReason(saved);

        return toRegistrationResponse(saved, pendingReason);
    }

    /**
     * Reintenta la clasificación con la IA de un incidente pendiente, solo el supervisor (RF-4). Si
     * la IA responde con valores válidos queda clasificado; si vuelve a fallar sigue pendiente y la
     * petición no falla (D11): la respuesta indica el motivo en {@code pendingReason} (D22).
     */
    @Transactional
    public IncidentRetryResponse retryClassification(User activeUser, Long id) {
        roleGuard.requireSupervisor(activeUser);//verifica que el rol sea supervisor 
        Incident incident =
                incidentRepository.findById(id).orElseThrow(() -> new IncidentNotFoundException(id));//extraigo el id del incidente 
        if (incident.getStatus().isFinal()) { //no se puede clasificar un incidente con estado resueldo 
            throw new IncidentClosedException(id);
        }
        if (incident.getClassificationStatus() != ClassificationStatus.PENDING) {//para clasificar un incidente debe estar con estado pendiente 
            throw new ClassificationNotPendingException(id);
        }
        auditService.record(id, IncidentEventAction.CLASSIFICATION_RETRIED, activeUser);//guarda el intento de clasificación en la base de datos 
        PendingReason pendingReason = classifyWithAiReason(incident);//llama a la IA (AiClient), que se conecta con python y ahi clasifica
        //Lo guarda en la base de datos  , si sale error lo guarda como pendiente  y muestra el error , si no guarda la clasificación 
        auditService.record(
                id,
                pendingReason == null
                        ? IncidentEventAction.AI_CLASSIFIED
                        : IncidentEventAction.CLASSIFICATION_FAILED,
                null);
        //guarda en la base de datos  y devuelve este oobjeto json , con el motivo si sigue pendiente
        return toRetryResponse(incidentRepository.save(incident), pendingReason);
    }

    /**
     * Pide la clasificación a la IA y, solo si trae los tres valores válidos del catálogo, la
     * aplica. Cualquier otro resultado deja el incidente pendiente: nunca se propaga un fallo.
     *
     * @return el motivo del pendiente, o {@code null} si el incidente quedó clasificado (D22)
     */
    private PendingReason classifyWithAiReason(Incident incident) {
        AiResult<ClassificationResponse> result =
                aiClient.classify(
                        new ClassificationRequest(
                                incident.getId(),
                                incident.getTitle(),
                                incident.getDescription(),
                                catalog()));
        if (result instanceof AiResult.Rejected<ClassificationResponse> rejected//Mira lo que esta haciendo esta diciendo si 
                                                                                //ClassificationResponse  devuelve un error  y el error es que 
                                                                                //la IA devuelve codigo 422 que es hay poco contexto para clasificar 
                && INSUFFICIENT_INFORMATION_CODE.equals(rejected.errorCode())) { //entonces devuelve insufieciente información y lo pone estado pendiente
            return PendingReason.INSUFFICIENT_INFORMATION;
        }
        if (!(result instanceof AiResult.Success<ClassificationResponse> success)) {
            return PendingReason.AI_FAILED;
        }
        ClassificationResponse answer = success.value();
        IncidentType type = toCatalogValue(IncidentType.class, answer.type());
        Priority priority = toCatalogValue(Priority.class, answer.priority());
        Area area = toCatalogValue(Area.class, answer.area());

        //devuelve los datos
        if (type != null && priority != null && area != null) {
            incident.classifyByAi(type, priority, area);
            return null;
        }
        return PendingReason.AI_FAILED;
    }

    private static AiCatalog catalog() {
        return new AiCatalog(names(IncidentType.values()), names(Priority.values()), names(Area.values()));
    }

    private static List<String> names(Enum<?>[] values) {
        return Arrays.stream(values).map(Enum::name).toList();
    }

    private static <E extends Enum<E>> E toCatalogValue(Class<E> catalog, String value) {
        if (value == null) {
            return null;
        }
        try {
            return Enum.valueOf(catalog, value.trim());
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    /**
     * Devuelve una página de los incidentes visibles, del más reciente al más antiguo: todos para el
     * supervisor, solo los asignados al técnico. Los filtros se aplican antes de paginar. Una página
     * fuera de rango llega vacía con los totales reales (RF-8). Solo el técnico que mira la vista
     * Activos recibe el orden por urgencia: prioridad y, a igual prioridad, el más antiguo primero.
     */
    @Transactional(readOnly = true)
    public IncidentListResponse listIncidents(
            User activeUser, IncidentListFilter filter, int page, int size) {
        if (page < 0) {
            throw new InvalidPageParameterException("page", page, "No puede ser negativo.");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new InvalidPageParameterException(
                    "size", size, "Debe estar entre 1 y " + MAX_PAGE_SIZE + ".");
        }
        // Un desplazamiento que no cabe en un entero hace fallar la consulta: como está fuera de
        // rango, se consulta la primera página solo para conocer los totales.
        boolean unreachable = (long) page * size > Integer.MAX_VALUE;
        //que muestre ttodos los incidentes segun el filtro que ponga para que cree la consulta sql  y ejecute
        // El técnico ve primero lo urgente y antiguo de sus activos; el resto, lo más reciente (RF-8).
        boolean byUrgency = activeUser.getRole() == Role.TECHNICIAN && filter.view() == IncidentView.ACTIVE;
        Specification<Incident> conditions = toConditions(activeUser, filter);
        if (byUrgency) {
            conditions = conditions.and(IncidentSpecifications.orderedByUrgency());
        }
        Page<Incident> visible =
                incidentRepository.findAll(
                        conditions,
                        PageRequest.of(
                                unreachable ? 0 : page,
                                size,
                                byUrgency ? Sort.unsorted() : LIST_ORDER));
        //el map transforma cada incidente de la pagina en un IncidentResponse y to list lo pone en una lista
        List<IncidentResponse> incidents =
                unreachable
                        ? List.of() //lista vacia inmutable
                        : visible.getContent().stream().map(IncidentService::toResponse).toList();
        return IncidentListResponse.of(
                incidents, page, size, visible.getTotalElements(), visible.getTotalPages());
    }

    /** Reúne lo que el usuario puede ver y los filtros pedidos; todas las condiciones se cumplen. */
    private static Specification<Incident> toConditions(User activeUser, IncidentListFilter filter) {
        List<Specification<Incident>> conditions = new ArrayList<>();//permite ejecutr una funcion 
        //si es un tecnico solo puede ver los incidentes que tiene asignados , el supervisor los ve todos
        if (activeUser.getRole() != Role.SUPERVISOR) {
            conditions.add(IncidentSpecifications.assignedTo(activeUser));
        }
        if (filter.priority() != null) {
            conditions.add(IncidentSpecifications.hasPriority(filter.priority()));
        }
        if (filter.status() != null) {
            conditions.add(IncidentSpecifications.hasStatus(filter.status()));
        }
        if (filter.classification() == ClassificationFilter.PENDING) {
            conditions.add(IncidentSpecifications.pendingClassification());
        }
        if (filter.unassigned()) {
            conditions.add(IncidentSpecifications.unassigned());
        }
        if (filter.pendingReview()) {
            conditions.add(IncidentSpecifications.pendingReview());
        }
        if (filter.open()) {
            conditions.add(IncidentSpecifications.open());
        }
        if (filter.view() == IncidentView.ACTIVE) {
            conditions.add(IncidentSpecifications.open());
        }
        if (filter.view() == IncidentView.FINISHED) {
            conditions.add(IncidentSpecifications.finished());
        }
        if (filter.query() != null && !filter.query().isBlank()) {
            conditions.add(IncidentSpecifications.titleOrCodeContains(filter.query().strip()));
        }
        return Specification.allOf(conditions);
    }

    /**
     * Detalle de un incidente (RF-9). El supervisor puede ver cualquiera; el técnico solo los que
     * tiene asignados.
     */
    @Transactional(readOnly = true)
    public IncidentDetailResponse getIncident(User activeUser, Long id) {
        Incident incident =
                incidentRepository.findById(id).orElseThrow(() -> new IncidentNotFoundException(id));
        //si el inciente no ha sido asignado aun tecnico  , es decir el incidente se encuentra e la cuenta del supervisor  y se
        //identifico que este usuario esta logeado y esta en la base de datos .Devuelve true  
        boolean ownIncident =//si el incidente no ha sido asignado aun tecnico
                incident.getAssignedTo() != null
                        && incident.getAssignedTo().getId().equals(activeUser.getId());
        //si el rol es diferente que el supervisor y el incidente le pertenece aun tecnico , hay que verificar 
        //si el usuario que tiene la sección actual es al que ha sido seleccionado para resolver el incidente , sino sale error 
        if (activeUser.getRole() != Role.SUPERVISOR && !ownIncident) {
            throw new RoleNotAllowedException("Solo puedes ver los incidentes que tienes asignados.");
        }

        return toDetailResponse(incident);
    }

    /**
     * Fija tipo, prioridad y área a mano, solo el supervisor (RF-6). Los tres valores son
     * obligatorios y deben pertenecer al catálogo.
     */
    @Transactional
    public IncidentDetailResponse classifyManually(
            User activeUser, Long id, ClassifyIncidentRequest request) {
        roleGuard.requireSupervisor(activeUser);//mira que es el supervisor 
        IncidentType type = parseCatalogValue(IncidentType.class, "type", request.type());//esto verifica que esta dentro del enum el valor que el 
        Priority priority = parseCatalogValue(Priority.class, "priority", request.priority());//usuario quiere cambiar 
        Area area = parseCatalogValue(Area.class, "area", request.area());

        Incident incident =
                incidentRepository.findById(id).orElseThrow(() -> new IncidentNotFoundException(id));//encontrar el incidente que se quiere cambiar 
        incident.classifyManually(type, priority, area);
        auditService.record(id, IncidentEventAction.MANUALLY_CLASSIFIED, activeUser);
        // Si el nuevo área excluye al técnico actual, el incidente vuelve a Registrado sin técnico.
        //Si cambia el area del incidente y el tecnico asignado no pertenece a esa area , se retira la asignacion y se cambia el estado del incidente a registrado
        if (incident.assignmentExcludedByArea()) {
            incident.withdrawAssignment(
                    stateMachine.transition(incident.getStatus(), IncidentAction.UNASSIGN_BY_AREA_CHANGE));
            auditService.record(id, IncidentEventAction.UNASSIGNED_BY_AREA_CHANGE, activeUser);
        }
        return toDetailResponse(incidentRepository.save(incident));//guarda en la base de datos  y se lo envia al todetailresponse y lo envia al enpoind 
    }

    /**
     * Asigna un incidente clasificado a un técnico de su área, solo el supervisor (RF-7). Registra
     * técnico, fecha y supervisor; el estado resultante lo fija la máquina de estados.
     */
    @Transactional
    public IncidentDetailResponse assignIncident(User activeUser, Long id, AssignIncidentRequest request) {
        roleGuard.requireSupervisor(activeUser);//mira que es el supervisor
        if (request.technicianId() == null) {//el id del tecnico tiene que estar registrado en la base de datos 
            throw new MissingFieldException("technicianId");
        }

        Incident incident =
                incidentRepository.findById(id).orElseThrow(() -> new IncidentNotFoundException(id));//busca el incidente
        User technician =
                userRepository
                        .findById(request.technicianId())//busca el id del tecnico
                        .filter(user -> user.getRole() == Role.TECHNICIAN)//mira que su rol sea tecnico 
                        .orElseThrow(() -> new InvalidTechnicianException(request.technicianId()));//si no es tecnico sale error 

        // Los estados finales y la clasificación pendiente se rechazan antes que la transición o asignación del incidente a un técnico.
        if (incident.getStatus().isFinal()) {
            throw new IncidentClosedException(id);
        }
        //state maching permite cambiar el estado del incidente de registrado a asignado , de asignado a en progreso , de en progreso a resuelto , etc
        //CAMBIA EL estado de un incidente de registrado a asignado
        IncidentAction action =
                incident.getStatus() == IncidentStatus.REGISTERED
                        ? IncidentAction.ASSIGN
                        : IncidentAction.REASSIGN;
        IncidentStatus target = stateMachine.transition(incident.getStatus(), action);
        incident.assignTo(technician, activeUser, target, clock.instant());//asgina el icidente
        auditService.record(
                id,
                action == IncidentAction.ASSIGN
                        ? IncidentEventAction.ASSIGNED
                        : IncidentEventAction.REASSIGNED,
                activeUser);
        return toDetailResponse(incidentRepository.save(incident));//lo guarda en la base de datos y lo devuelve al enpoind 
    }

    /**
     * Inicia el trabajo de un incidente (RF-10). Solo lo puede pedir el técnico asignado; el estado
     * resultante lo fija la máquina de estados.
     */
    @Transactional
    public IncidentDetailResponse startIncident(User activeUser, Long id) {
        Incident incident =
                incidentRepository.findById(id).orElseThrow(() -> new IncidentNotFoundException(id));
        if (!incident.isAssignedTo(activeUser)) {//entonces mira incident.isAssignedTo(activeUser) esto si devuelve true significa que el tecnico asignado es igual al tencioc loggeado 
                                                //entonces "!" esto cambia de true a false entonces  solo si el boleano devuelve true lanza la excepción , sino no . 
            throw new RoleNotAllowedException("Solo el técnico asignado puede iniciar el incidente.");
        }
        if (incident.getStatus().isFinal()) {
            throw new IncidentClosedException(id);
        }
        //cambia el estado del incidente a empezado
        IncidentStatus target = stateMachine.transition(incident.getStatus(), IncidentAction.START);
        incident.start(target, Instant.now());
        auditService.record(id, IncidentEventAction.STARTED, activeUser);
        return toDetailResponse(incidentRepository.save(incident));
    }

    /**
     * Resuelve un incidente con su solución (RF-12). Solo lo puede pedir el técnico asignado; el
     * estado resultante lo fija la máquina de estados y la longitud mínima la exige el incidente.
     */
    @Transactional
    public IncidentDetailResponse resolveIncident(User activeUser, Long id, ResolveIncidentRequest request) {
        Incident incident =
                incidentRepository.findById(id).orElseThrow(() -> new IncidentNotFoundException(id));
        if (!incident.isAssignedTo(activeUser)) {
            throw new RoleNotAllowedException("Solo el técnico asignado puede resolver el incidente.");
        }
        if (incident.getStatus().isFinal()) {
            throw new IncidentClosedException(id);
        }
        String solution = requireText(request.solution(), "solution");
        IncidentStatus target = stateMachine.transition(incident.getStatus(), IncidentAction.RESOLVE);
        incident.resolve(solution, target, Instant.now());//llama a este metodo para verificar si cumple con la cantidad minima de caracteres
        auditService.record(id, IncidentEventAction.RESOLVED, activeUser);
        // La solución queda PENDING_REVIEW y no se indexa: solo entra al histórico al aprobarla (D23).
        return toDetailResponse(incidentRepository.save(incident));//lo guarda en la base de datos y lo convierte a to detailresponse para que el backend se lo pase a angular . 
    }

    /**
     * Aprueba la solución de un incidente resuelto y la incorpora al histórico, solo el supervisor
     * (RF-13, D23). La indexación es idempotente en el servicio de IA: si falla, la solución sigue
     * pendiente de revisión, se registra el fallo y se puede aprobar de nuevo (RNF-8, D11).
     */
    @Transactional
    public IncidentDetailResponse approveSolution(User activeUser, Long id) {
        roleGuard.requireSupervisor(activeUser);
        Incident incident =
                incidentRepository.findById(id).orElseThrow(() -> new IncidentNotFoundException(id));
        if (incident.getStatus() != IncidentStatus.RESOLVED) {
            throw new IncidentNotResolvedException(id);
        }
        if (!incident.isSolutionPendingReview()) {//si el incidente no esta pediente de solucion que devuelva incidente ya asi supervisado por el supervisor 
            throw new SolutionAlreadyDecidedException(id);
        }
        boolean indexed = requestIndexing(incident);//pide indexar la solución a la IA 
        if (indexed) {//si sale true 
            incident.markSolutionIndexed();//lo marca como solucionado 
        }
        //guarda en la tabla incident_events si el incidente fue indexado o no . Todo esto para guardarlo en la auditoria
        auditService.record(
                id,
                indexed ? IncidentEventAction.INDEXED : IncidentEventAction.INDEXING_FAILED,
                activeUser);
        return toDetailResponse(incidentRepository.save(incident));
    }

    /**
     * Rechaza la solución de un incidente resuelto, solo el supervisor (RF-13, D23). No se indexa
     * ni se llama a la IA: la solución queda fuera del histórico para siempre.
     */
    @Transactional
    public IncidentDetailResponse rejectSolution(User activeUser, Long id) {
        roleGuard.requireSupervisor(activeUser);
        Incident incident =
                incidentRepository.findById(id).orElseThrow(() -> new IncidentNotFoundException(id));
        if (incident.getStatus() != IncidentStatus.RESOLVED) {
            throw new IncidentNotResolvedException(id);
        }
        //esta diciendo que el incidente esta resuelto y pendiente de revision sale true ,
        //pero este "!" hace que "if == false que salga error"
        if (!incident.isSolutionPendingReview()) {
            throw new SolutionAlreadyDecidedException(id);
        }
        incident.markSolutionRejected();//lo marca como rechazado la indexacion
        auditService.record(id, IncidentEventAction.SOLUTION_REJECTED, activeUser);//lo guarda en la base de datos de auditoria
        return toDetailResponse(incidentRepository.save(incident));//guarda el incidente 
    }

    /** Pide al servicio de IA indexar la solución; cualquier fallo se traduce a {@code false}. */
    private boolean requestIndexing(Incident incident) {
        AiResult<EmbeddingResponse> result =
                aiClient.index(
                        new EmbeddingRequest(
                                incident.getId(),
                                incident.getTitle(),
                                incident.getDescription(),
                                incident.getSolution(),
                                incident.getType().name(),
                                incident.getArea().name()));
        return result instanceof AiResult.Success<EmbeddingResponse> success
                && success.value() != null
                && success.value().indexed();
    }

    /**
     * Cierra un incidente sin solución indicando el motivo (RF-14). Solo lo puede pedir el técnico
     * asignado; el estado resultante lo fija la máquina de estados.
     */
    @Transactional
    public IncidentDetailResponse closeWithoutSolution(
            User activeUser, Long id, CloseIncidentRequest request) {
        Incident incident =
                incidentRepository.findById(id).orElseThrow(() -> new IncidentNotFoundException(id));
        //Lo que hace este "!" es convertir el booleano  asu valor contrario si devuelve true lo convierte y viceverda
        //entonces solo 
        if (!incident.isAssignedTo(activeUser)) {
            throw new RoleNotAllowedException("Solo el técnico asignado puede cerrar el incidente.");
        }
        if (incident.getStatus().isFinal()) {
            throw new IncidentClosedException(id);
        }
        ClosureReason reason = parseCatalogValue(ClosureReason.class, "reason", request.reason());
        IncidentStatus target =
                stateMachine.transition(incident.getStatus(), IncidentAction.CLOSE_WITHOUT_SOLUTION);
        incident.closeWithoutSolution(reason, target, Instant.now());
        auditService.record(id, IncidentEventAction.CLOSED_WITHOUT_SOLUTION, activeUser);
        return toDetailResponse(incidentRepository.save(incident));
    }

    private static <E extends Enum<E>> E parseCatalogValue(Class<E> catalog, String field, String value) {
        if (value == null || value.isBlank()) {
            throw new MissingFieldException(field);
        }
        try {
            return Enum.valueOf(catalog, value.trim());//si el valor esta dentro del enum  perfecto devuelve el valor  value , sino devuelve error
                                                       //diciendo que no se encuentra el valor dentro del enum  y lanza la excepcion InvalidCatalogValueException
        } catch (IllegalArgumentException ex) {
            throw new InvalidCatalogValueException(field, value);
        }
    }

    private static IncidentDetailResponse toDetailResponse(Incident incident) {
        return new IncidentDetailResponse(
                incident.getId(),
                incident.getTitle(),
                incident.getDescription(),
                incident.getStatus().name(),
                incident.getClassificationStatus().name(),
                incident.getType() == null ? null : incident.getType().name(),
                incident.getPriority() == null ? null : incident.getPriority().name(),
                incident.getArea() == null ? null : incident.getArea().name(),
                incident.getCreatedBy().getId(),
                incident.getAssignedTo() == null ? null : incident.getAssignedTo().getId(),
                incident.getAssignedBy() == null ? null : incident.getAssignedBy().getId(),
                incident.getSolution(),
                incident.getClosureReason() == null ? null : incident.getClosureReason().name(),
                incident.getCreatedAt(),
                incident.getAssignedAt(),
                incident.getStartedAt(),
                incident.getClosedAt(),
                incident.isIndexed(),
                incident.getKnowledgeStatus() == null ? null : incident.getKnowledgeStatus().name());
    }

    private static IncidentRetryResponse toRetryResponse(
            Incident incident, PendingReason pendingReason) {
        IncidentDetailResponse base = toDetailResponse(incident);
        return new IncidentRetryResponse(
                base.id(),
                base.title(),
                base.description(),
                base.status(),
                base.classificationStatus(),
                base.type(),
                base.priority(),
                base.area(),
                base.createdBy(),
                base.assignedTo(),
                base.assignedBy(),
                base.solution(),
                base.closureReason(),
                base.createdAt(),
                base.assignedAt(),
                base.startedAt(),
                base.closedAt(),
                base.indexed(),
                base.knowledgeStatus(),
                pendingReason == null ? null : pendingReason.name());
    }

    private static IncidentRegistrationResponse toRegistrationResponse(
            Incident incident, PendingReason pendingReason) {
        IncidentResponse base = toResponse(incident);
        return new IncidentRegistrationResponse(
                base.id(),
                base.title(),
                base.description(),
                base.status(),
                base.classificationStatus(),
                base.type(),
                base.priority(),
                base.area(),
                base.createdBy(),
                base.assignedTo(),
                base.assignedToName(),
                base.createdAt(),
                pendingReason == null ? null : pendingReason.name());
    }

    private static IncidentResponse toResponse(Incident incident) {
        return new IncidentResponse(
                incident.getId(),
                incident.getTitle(),
                incident.getDescription(),
                incident.getStatus().name(),
                incident.getClassificationStatus().name(),
                incident.getType() == null ? null : incident.getType().name(),
                incident.getPriority() == null ? null : incident.getPriority().name(),
                incident.getArea() == null ? null : incident.getArea().name(),
                incident.getCreatedBy().getId(),
                incident.getAssignedTo() == null ? null : incident.getAssignedTo().getId(),
                incident.getAssignedTo() == null ? null : incident.getAssignedTo().getFullName(),
                incident.getCreatedAt());
    }

    private static String requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new MissingFieldException(field);
        }
        return value.trim();
    }
}
