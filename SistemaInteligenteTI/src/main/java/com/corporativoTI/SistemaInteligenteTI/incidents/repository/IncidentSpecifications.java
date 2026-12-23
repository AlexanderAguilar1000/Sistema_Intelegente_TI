package com.corporativoTI.SistemaInteligenteTI.incidents.repository;

import com.corporativoTI.SistemaInteligenteTI.catalog.model.Priority;
import com.corporativoTI.SistemaInteligenteTI.incidents.model.ClassificationStatus;
import com.corporativoTI.SistemaInteligenteTI.incidents.model.Incident;
import com.corporativoTI.SistemaInteligenteTI.incidents.model.IncidentStatus;
import com.corporativoTI.SistemaInteligenteTI.incidents.model.KnowledgeStatus;
import com.corporativoTI.SistemaInteligenteTI.users.model.User;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Root;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import org.springframework.data.jpa.domain.Specification;

/**
 * Condiciones combinables sobre incidentes, aplicadas en la base de datos: filtran el listado
 * (RF-8, D17) y cuentan los indicadores (RF-15).
 *
 * <p>Cada método público devuelve un trozo de {@code WHERE}; no consulta nada por sí solo. La
 * consulta se ejecuta cuando el repositorio recibe la condición en {@code findAll} o {@code count}.
 * En ese momento Spring Data JPA entrega a cada lambda sus tres parámetros:
 *
 * <ul>
 *   <li>{@code root}: la entidad consultada, {@link Incident}; con él se eligen sus campos.
 *   <li>{@code query}: la consulta completa; aquí no se usa.
 *   <li>{@code builder}: fabrica las comparaciones (igual, mayor que, y, o, como).
 * </ul>
 *
 * <p>El SQL que acompaña a cada método es orientativo; el definitivo lo genera Hibernate.
 */
public final class IncidentSpecifications {

    private static final char ESCAPE = '\\';

    /** Formato de {@code to_char}: al menos cuatro cifras, sin recortar los números más largos. */
    private static final String CODE_NUMBER_FORMAT = "FM9999999999999990000";

    /** Constructor privado: la clase solo tiene métodos estáticos y no se instancia. */
    private IncidentSpecifications() {}

    /**
     * Incidentes asignados a un técnico. Limita lo que el técnico puede ver en el listado y en sus
     * indicadores.
     *
     * <p>SQL: {@code assigned_to = :technicianId}
     *
     * @param technician técnico responsable de los incidentes buscados
     * @return la condición
     */
    public static Specification<Incident> assignedTo(User technician) {
        return (root, query, builder) -> builder.equal(root.get("assignedTo"), technician);
    }

    /**
     * Incidentes que tienen una prioridad. Los pendientes de clasificar no tienen prioridad, así que quedan
     * fuera.
     *
     * <p>SQL: {@code priority = :priority}
     *
     * @param priority prioridad buscada
     * @return la condición
     */
    public static Specification<Incident> hasPriority(Priority priority) {
        return (root, query, builder) -> builder.equal(root.get("priority"), priority);
    }

    /**
     * Incidentes que están en un estado concreto del ciclo de vida.
     *
     * <p>SQL: {@code status = :status}
     *
     * @param status estado buscado
     * @return la condición
     */
    public static Specification<Incident> hasStatus(IncidentStatus status) {
        return (root, query, builder) -> builder.equal(root.get("status"), status);
    }

    /**
     * Incidentes pendientes de clasificación: aún sin tipo, prioridad ni área.
     *
     * <p>SQL: {@code classification_status = 'PENDING'}
     *
     * @return la condición
     */
    public static Specification<Incident> pendingClassification() {
        return (root, query, builder) ->
                builder.equal(root.get("classificationStatus"), ClassificationStatus.PENDING);
    }

    /**
     * Incidentes sin asignar: Registrados y ya clasificados, es decir, los que se pueden asignar y
     * aún no tienen técnico. Un pendiente de clasificación no cuenta como sin asignar.
     *
     * <p>SQL: {@code status = 'REGISTERED' AND classification_status <> 'PENDING'}
     *
     * @return la condición
     */
    public static Specification<Incident> unassigned() {
        return (root, query, builder) ->
                builder.and(
                        builder.equal(root.get("status"), IncidentStatus.REGISTERED),
                        builder.notEqual(
                                root.get("classificationStatus"), ClassificationStatus.PENDING));
    }

    /**
     * Soluciones por revisar: Resueltos cuya solución espera la decisión del supervisor (RF-13,
     * D23). Las indexadas y las rechazadas ya están decididas y no cuentan.
     *
     * <p>SQL: {@code status = 'RESOLVED' AND knowledge_status = 'PENDING_REVIEW'}
     *
     * @return la condición
     */
    public static Specification<Incident> pendingReview() {
        return (root, query, builder) ->
                builder.and(
                        builder.equal(root.get("status"), IncidentStatus.RESOLVED),
                        builder.equal(root.get("knowledgeStatus"), KnowledgeStatus.PENDING_REVIEW));
    }

    /**
     * Incidentes abiertos: en cualquier estado que no sea final, o sea, ni Resueltos ni Cerrados
     * sin solución (RF-15). La lista de estados sale de {@link IncidentStatus#isFinal()}.
     *
     * <p>SQL: {@code status IN ('REGISTERED', 'ASSIGNED', 'IN_PROGRESS')}
     *
     * @return la condición
     */
    public static Specification<Incident> open() {
        List<IncidentStatus> openStatuses =
                Arrays.stream(IncidentStatus.values()).filter(status -> !status.isFinal()).toList();
        //devuelve root la tabla identificada , la consulta , las comparaciones like, etc 
        return (root, query, builder) -> root.get("status").in(openStatuses);//función lambda filtra la tabla con incidentes que no esten resueltos ni cerrados
    }                                                                        //consulta a la base de datos y filtra los incidentes que tienen ese estado 

    /**
     * Incidentes finalizados: Resueltos y Cerrados sin solución, lo contrario de {@link #open()}
     * (RF-8).
     *
     * <p>SQL: {@code status IN ('RESOLVED', 'CLOSED_WITHOUT_SOLUTION')}
     *
     * @return la condición
     */
    public static Specification<Incident> finished() {
        List<IncidentStatus> finalStatuses =
                Arrays.stream(IncidentStatus.values()).filter(IncidentStatus::isFinal).toList();
        return (root, query, builder) -> root.get("status").in(finalStatuses);
    }

    /**
     * Orden por urgencia: prioridad (Alta, Media, Baja y, al final, sin prioridad), después el más
     * antiguo primero y, a igual fecha, el de menor id para que la paginación sea estable (RF-8).
     * No filtra nada: solo fija el {@code ORDER BY}, así que debe usarse con una página sin orden
     * propio, que de lo contrario lo sustituiría. En la consulta de conteo Spring Data lo descarta.
     *
     * <p>La prioridad se guarda como texto, de ahí el {@code CASE}: ordenar por la columna sería
     * alfabético (Alta, Baja, Media).
     *
     * <p>SQL: {@code ORDER BY CASE priority WHEN 'HIGH' THEN 1 WHEN 'MEDIUM' THEN 2 WHEN 'LOW' THEN 3
     * ELSE 4 END, created_at ASC, id ASC}
     *
     * @return la condición, que no restringe ningún incidente
     */
    public static Specification<Incident> orderedByUrgency() {
        return (root, query, builder) -> {
            Expression<Integer> rank =
                    builder.<Integer>selectCase()
                            .when(builder.equal(root.get("priority"), Priority.HIGH), 1)
                            .when(builder.equal(root.get("priority"), Priority.MEDIUM), 2)
                            .when(builder.equal(root.get("priority"), Priority.LOW), 3)
                            .otherwise(4);
            query.orderBy(
                    builder.asc(rank),
                    builder.asc(root.get("createdAt")),
                    builder.asc(root.get("id")));
            return builder.conjunction();
        };
    }

    /**
     * Incidentes creados en un instante o después. Se usa para contar los de los últimos 7 días
     * (RF-15).
     *
     * <p>SQL: {@code created_at >= :from}
     *
     * @param from instante inicial, incluido
     * @return la condición
     */
    public static Specification<Incident> createdSince(Instant from) {
        return (root, query, builder) ->
                builder.greaterThanOrEqualTo(root.get("createdAt"), from);
    }

    /**
     * Incidentes resueltos dentro de un periodo según su fecha de resolución, se crearan cuando se
     * crearan (RF-15). Los cerrados sin solución no cuentan, aunque también tengan fecha de cierre.
     *
     * <p>SQL: {@code status = 'RESOLVED' AND closed_at >= :from AND closed_at < :to}
     *
     * @param from inicio del periodo, incluido
     * @param to fin del periodo, excluido
     * @return la condición
     */
    public static Specification<Incident> resolvedBetween(Instant from, Instant to) {
        return (root, query, builder) ->
                builder.and(
                        builder.equal(root.get("status"), IncidentStatus.RESOLVED),
                        builder.greaterThanOrEqualTo(root.get("closedAt"), from),
                        builder.lessThan(root.get("closedAt"), to));
    }

    /**
     * Búsqueda por texto: incidentes cuyo título o código contienen lo escrito, sin distinguir
     * mayúsculas.
     *
     * <p>SQL: {@code lower(title) LIKE '%texto%' OR lower(codigo) LIKE '%texto%'}
     *
     * @param text texto a buscar
     * @return la condición
     */
    public static Specification<Incident> titleOrCodeContains(String text) {
        //aqui tiene todo lo necesario para hacer la conslta sql  solo lo crea la consulta no la ejecuta en indidenteservice en la linea 198 lo ejecuta 
        //la base de dtos y extrae la consulta para mostrar los incidentes que cumplen con esos requerimientos 
        String pattern = "%" + escapeWildcards(text.toLowerCase(Locale.ROOT)) + "%";
        return (root, query, builder) ->
                builder.or(
                        builder.like(builder.lower(root.get("title")), pattern, ESCAPE),
                        builder.like(builder.lower(code(root, builder)), pattern, ESCAPE));
    }

    /**
     * Compone el código visible del incidente, {@code INC-AAAA-NNNN}: año de creación e id. No se
     * guarda en la tabla, así que se arma en la propia consulta con el mismo formato que muestra la
     * interfaz.
     *
     * <p>SQL: {@code 'INC-' || to_char(created_at, 'YYYY') || '-' || to_char(id, formato)}
     *
     * @param root entidad consultada, de la que salen la fecha de creación y el id
     * @param builder fábrica de expresiones de la consulta
     * @return la expresión que calcula el código en la base de datos
     */
    private static Expression<String> code(Root<Incident> root, CriteriaBuilder builder) {
        Expression<String> year =
                builder.function(
                        "to_char", String.class, root.get("createdAt"), builder.literal("YYYY"));
        Expression<String> number =
                builder.function(
                        "to_char",
                        String.class,
                        root.get("id"),
                        builder.literal(CODE_NUMBER_FORMAT));
        return builder.concat(
                builder.concat(builder.concat("INC-", year), "-"), number);
    }

    /**
     * Antepone el carácter de escape a los comodines de {@code LIKE} ({@code %} y {@code _}) para
     * que lo que escriba el usuario se busque como texto normal. Por ejemplo, buscar "100%" no
     * encuentra "1000".
     *
     * @param text texto escrito por el usuario
     * @return el mismo texto con los comodines escapados
     */
    private static String escapeWildcards(String text) {
        return text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
