package com.dynamika.buildwise.identity.mapper;

import com.dynamika.buildwise.identity.dto.AccessRequestResponse;
import com.dynamika.buildwise.identity.dto.CompanyRequest;
import com.dynamika.buildwise.identity.dto.CompanyResponse;
import com.dynamika.buildwise.identity.dto.RegistrationRequest;
import com.dynamika.buildwise.identity.dto.UserResponse;
import com.dynamika.buildwise.identity.dto.UserUpdateRequest;
import com.dynamika.buildwise.identity.model.AccessRequest;
import com.dynamika.buildwise.identity.model.Company;
import com.dynamika.buildwise.identity.model.UserProfile;
import java.util.UUID;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.NullValuePropertyMappingStrategy;

/**
 * Convertit entre les entités et les DTO ; MapStruct écrit le code à la compilation.
 * L'id et les relations sont posés ailleurs : par Hibernate et par le service.
 */
@Mapper(componentModel = "spring")
public abstract class IdentityMapper {

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "users", ignore = true)
    public abstract Company toModel(CompanyRequest request);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "users", ignore = true)
    public abstract Company update(@MappingTarget Company company, CompanyRequest request);

    public abstract CompanyResponse toResponse(Company company);

    // Le mot de passe de la demande n'a pas de champ dans UserProfile : il n'est pas copié.
    // Sans mot de passe donné, on sait que la personne n'a pas encore choisi le sien ; sinon on ne sait pas.
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "link", ignore = true)
    @Mapping(target = "passwordChosen", expression = "java(request.password() == null ? Boolean.FALSE : null)")
    @Mapping(source = "company", target = "company")
    public abstract UserProfile toModel(RegistrationRequest request, String keycloakId, Company company);

    // keycloakId et email ne changent pas ; un contactEmail absent non plus.
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "link", ignore = true)
    @Mapping(target = "passwordChosen", ignore = true)
    @Mapping(target = "contactEmail", nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    @Mapping(target = "keycloakId", ignore = true)
    @Mapping(target = "email", ignore = true)
    @Mapping(source = "company", target = "company")
    public abstract UserProfile update(@MappingTarget UserProfile user, UserUpdateRequest request, Company company);

    @Mapping(source = "company.id", target = "companyId")
    public abstract UserResponse toResponse(UserProfile user);

    public abstract AccessRequestResponse toResponse(AccessRequest request, UUID companyId);
}
