package com.dynamika.buildwise.evaluation.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.dynamika.buildwise.evaluation.client.GroqClient;
import com.dynamika.buildwise.evaluation.dto.ReviewAnalysisRequest;
import com.dynamika.buildwise.evaluation.dto.ReviewAnalysisRequest.Candidate;
import com.dynamika.buildwise.evaluation.dto.ReviewDraft;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

// Le vrai Groq, avec la vraie clé (GROQ_API_KEY) : seulement si GROQ_LIVE_TEST=true. Noms inventés.
@EnabledIfEnvironmentVariable(named = "GROQ_LIVE_TEST", matches = "true")
class GroqLiveTest {
    @Test
    void aFrenchSentenceBecomesADraft() {
        UUID ali = UUID.randomUUID();
        UUID mourad = UUID.randomUUID();
        ReviewAnalyst analyst = new ReviewAnalyst(List.of(new GroqClient(
                System.getenv("GROQ_API_KEY"), "openai/gpt-oss-120b",
                System.getenv().getOrDefault("GROQ_URL", "https://api.groq.com/openai"))));

        ReviewDraft draft = analyst.analyse(new ReviewAnalysisRequest(
                "Mourad a fini le mur à temps, travail très propre, mais il n'a porté pas son casque.",
                List.of(new Candidate(ali, "Ali Exemple"), new Candidate(mourad, "Mourad Exemple"))));

        System.out.println("REPONSE  ouvrier trouvé : " + (mourad.equals(draft.workerId()) ? "Mourad Exemple" : "non"));
        System.out.println("REPONSE  qualité, délais, sécurité, autonomie, propreté : " + draft.marks());
        System.out.println("REPONSE  commentaire : " + draft.comment());
        assertThat(draft.workerId()).isEqualTo(mourad);
        assertThat(draft.marks().get(2)).as("sécurité, sans casque").isNotNull().isLessThanOrEqualTo(2);
    }
}
