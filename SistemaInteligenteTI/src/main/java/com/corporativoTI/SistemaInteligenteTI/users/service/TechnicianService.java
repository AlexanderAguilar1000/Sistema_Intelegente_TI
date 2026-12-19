package com.corporativoTI.SistemaInteligenteTI.users.service;

import com.corporativoTI.SistemaInteligenteTI.catalog.model.Area;
import com.corporativoTI.SistemaInteligenteTI.users.dto.CreateTechnicianRequest;
import com.corporativoTI.SistemaInteligenteTI.users.exception.InvalidAreaException;
import com.corporativoTI.SistemaInteligenteTI.users.exception.InvalidFullNameException;
import com.corporativoTI.SistemaInteligenteTI.users.exception.MissingFieldException;
import com.corporativoTI.SistemaInteligenteTI.users.exception.UsernameAlreadyExistsException;
import com.corporativoTI.SistemaInteligenteTI.users.dto.UserResponse;
import com.corporativoTI.SistemaInteligenteTI.users.model.Role;
import com.corporativoTI.SistemaInteligenteTI.users.model.User;
import com.corporativoTI.SistemaInteligenteTI.users.repository.UserRepository;
import java.util.List;
import java.text.Normalizer;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;

/** Casos de uso sobre técnicos: darlos de alta con su área (RF-2). */
@Service
public class TechnicianService {

    private static final Pattern FULL_NAME_PATTERN =
            Pattern.compile("\\p{L}+(?:[ '’\\-]\\p{L}+)*");

    private final UserRepository userRepository;
    private final RoleGuard roleGuard;

    public TechnicianService(UserRepository userRepository, RoleGuard roleGuard) {
        this.userRepository = userRepository;
        this.roleGuard = roleGuard;
    }

    /** Solo un supervisor puede dar de alta técnicos (RF-1, RF-2). */
    public UserResponse createTechnician(User activeUser, CreateTechnicianRequest request) {
        roleGuard.requireSupervisor(activeUser);//verifica si es el supervisor el que esta modificando
        String fullName = requireValidFullName(request.fullName());
        String username = requireText(request.username(), "username");
        String areaText = requireText(request.area(), "area");

        //si existe el área 
        Area area = parseArea(areaText);

        if (userRepository.existsByUsername(username)) {
            throw new UsernameAlreadyExistsException(username);
        }

        User technician = new User();
        technician.setFullName(fullName);
        technician.setUsername(username);
        technician.setRole(Role.TECHNICIAN);
        technician.setArea(area);
        User saved = userRepository.save(technician);

        return new UserResponse(
                saved.getId(), saved.getFullName(), saved.getRole().name(), saved.getArea().name());
    }


    //en el propio service esta la logica de negocio y las validaciones
    //cuando detexte un error llama a la clase que lo quehace es invocar el error , ese error
    //es pasado al endpoind y eso le da al fronted para que lo muestre
    /** Técnicos de un área, para ofrecer solo ellos al asignar un incidente (RF-7). */
    public List<UserResponse> listTechniciansByArea(User activeUser, String areaText) {
        roleGuard.requireSupervisor(activeUser);
        Area area = parseArea(requireText(areaText, "area"));
        return userRepository.findByRoleAndAreaOrderByFullName(Role.TECHNICIAN, area).stream()
                .map(user -> new UserResponse(
                        user.getId(), user.getFullName(), user.getRole().name(), user.getArea().name()))
                .toList();
    }

    /** Todos los técnicos sin importar su área; solo el supervisor la consulta (RF-1). */
    public List<UserResponse> listAllTechnicians(User activeUser) {
        roleGuard.requireSupervisor(activeUser);
        return userRepository.findByRoleOrderByFullName(Role.TECHNICIAN).stream()
                .map(user -> new UserResponse(
                        user.getId(), user.getFullName(), user.getRole().name(), user.getArea().name()))
                .toList();
    }

    private static String requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new MissingFieldException(field);
        }
        return value.trim();//devuelve el texto eliminando los espacios
    }

    /** Solo letras (con tildes y ñ), separadas por espacios, apóstrofes o guiones: sin números ni símbolos. */
    private static String requireValidFullName(String value) {
        // NFC une cada letra con su tilde (el texto pegado puede traerlas separadas) y los
        // espacios repetidos se reducen a uno: ninguno de los dos es un símbolo (RF-2).
        String fullName =
                Normalizer.normalize(requireText(value, "fullName"), Normalizer.Form.NFC)
                        .replaceAll(" {2,}", " ");
        if (!FULL_NAME_PATTERN.matcher(fullName).matches()) {
            throw new InvalidFullNameException();
        }
        return fullName;
    }

    //devuelve el area
    private static Area parseArea(String value) {
        try {
            return Area.valueOf(value);
        } catch (IllegalArgumentException ex) {
            throw new InvalidAreaException(value);
        }
    }
}
