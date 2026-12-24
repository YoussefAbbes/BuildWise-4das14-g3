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
 * Convertit entre les entités (model) et les DTO.
 * MapStruct écrit le code à la compilation (IdentityMapperImpl) : on déclare seulement les méthodes.
 * Spring l'injecte comme un bean.
 *
 * Pas d'id ici : Hibernate le génère à l'enregistrement. À la modification, le service passe l'entité chargée à
 * update(...) et Hibernate enregistre les changements à la fin de la transaction.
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
