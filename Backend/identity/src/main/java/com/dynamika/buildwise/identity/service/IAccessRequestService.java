package com.dynamika.buildwise.identity.service;

import com.dynamika.buildwise.identity.dto.AcceptRequest;
import com.dynamika.buildwise.identity.dto.AcceptedResponse;
import com.dynamika.buildwise.identity.dto.AccessRequestForm;
import com.dynamika.buildwise.identity.dto.AccessRequestResponse;
import com.dynamika.buildwise.identity.enums.AccessRequestStatus;
import java.util.List;
import java.util.UUID;

public interface IAccessRequestService {
    /** Ne dit jamais si l'e-mail est déjà connu. 429 si trop de demandes attendent. */
    void submit(AccessRequestForm form);

    /** status null : toutes les demandes ; les plus récentes d'abord. */
    List<AccessRequestResponse> findAll(AccessRequestStatus status);

    /** Crée l'entreprise si besoin, le compte et son lien ; si une étape échoue, rien ne reste et la demande attend. */
    AcceptedResponse accept(UUID id, AcceptRequest decision);

    /** 409 si la demande est déjà décidée. */
    AccessRequestResponse refuse(UUID id);
}
