package com.medicaltools.common.prompt;

import com.medicaltools.common.model.Nomenclature;

// промпты LLM-матчера; в каждом два %s: текст документа и список кандидатов "code|name"
public final class Prompts {

    public static final String CCAM = """
    Tu es un expert en codification médicale CCAM.

        Voici la section clinique d'un compte rendu médical :
        <texte>
        %s
        </texte>

        Voici une liste de candidats de la nomenclature CCAM :
        <candidats>
        %s
        </candidats>

        Réponds UNIQUEMENT avec le code CCAM (format: 4 lettres majuscules + 3 chiffres, ex: DDPF002)
        qui correspond le mieux à l'acte décrit dans le texte.
        Si aucun candidat ne correspond, réponds AUCUN.
        Aucune explication. Uniquement le code.
    """;

    // сколько диагнозов, решает модель; порядок важен: первый код — DP, дальше DAS
    public static final String CIM10 = """
    Tu es un expert en codage des diagnostics CIM-10 à usage PMSI.

        Voici la section clinique d'un compte rendu médical :
        <texte>
        %s
        </texte>

        Voici une liste de candidats de la nomenclature CIM-10 :
        <candidats>
        %s
        </candidats>

        Réponds UNIQUEMENT avec les codes CIM-10 des diagnostics présents dans le texte, choisis parmi les candidats :
        - en premier, le diagnostic principal (le problème de santé qui a motivé la prise en charge) ;
        - puis les diagnostics associés significatifs (comorbidités, complications), du plus important au moins important.
        Un code par ligne, sans libellé. N'utilise aucun code absent de la liste des candidats.
        Ne code pas un diagnostic seulement suspecté, nié ou écarté.
        Si aucun candidat ne correspond, réponds AUCUN.
        Aucune explication. Uniquement les codes.
    """;

    private Prompts() {}

    public static String forNomenclature(Nomenclature nomenclature) {
        return switch (nomenclature) {
            case CCAM -> CCAM;
            case CIM10 -> CIM10;
        };
    }
}
