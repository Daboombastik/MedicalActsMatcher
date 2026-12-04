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

    // выбор кода для одного выписанного диагноза (PerItemPipeline): у каждого диагноза свои кандидаты,
    // поэтому до модели доходят и коды, которые в общем списке были бы за пределами topK.
    // Три %s: текст документа (для уточнения), диагноз, кандидаты "code|libellé [синонимы]"
    public static final String CIM10_ITEM = """
    Tu es un expert en codage des diagnostics CIM-10 à usage PMSI.

        Voici la section clinique d'un compte rendu médical :
        <texte>
        %s
        </texte>

        Diagnostic à coder : %s

        Voici une liste de candidats (code|libellé, entre crochets d'autres termes désignant le même code) :
        <candidats>
        %s
        </candidats>

        Choisis parmi les candidats le code qui correspond le mieux à ce diagnostic,
        le plus précis que le texte permet de justifier.
        Si aucun candidat ne correspond à ce diagnostic, réponds AUCUN.
        Réponds UNIQUEMENT avec un seul code, sans libellé ni explication.
    """;

    // шаг перед поиском кандидатов CIM-10: модель выписывает диагнозы словами, по каждому ищем кандидатов отдельно.
    // Эмбеддинг всего текста тянет к операции, а не к диагнозам; один %s — текст документа.
    // Конкретных болезней в примерах нет намеренно: phi4-mini выдавала пример за диагноз пациента.
    // Слов "CIM-10"/"codage" тоже нет: qwen3-instruct на них начинала бесконечно перечислять коды
    public static final String CIM10_DIAGNOSES = """
    Tu es un médecin expert.

        Voici la section clinique d'un compte rendu médical :
        <texte>
        %s
        </texte>

        Liste les diagnostics (maladies, problèmes de santé) pris en charge ou significatifs pour ce séjour.
        Déduis la maladie à partir des actes réalisés.
        Nomme chaque diagnostic en toutes lettres comme la maladie sous-jacente, avec un terme médical français standard,
        et non comme la description d'une lésion, d'une localisation ou d'un résultat d'examen.
        Écris un diagnostic par ligne, le plus important en premier.
        Ne cite ni code, ni acte, ni médicament. N'inclus pas un diagnostic seulement suspecté, nié ou écarté.
        Si aucun diagnostic n'est identifiable, réponds AUCUN.
        Aucune explication.
    """;

    // то же для CCAM: модель выписывает выполненные акты короткими фразами, по каждой ищем кандидатов.
    // bge-m3 на всём тексте ставила нужный акт далеко за topK. Без "CCAM" и без конкретных примеров —
    // по тем же причинам, что и в CIM10_DIAGNOSES
    public static final String CCAM_ACTS = """
    Tu es un médecin expert.

        Voici la section clinique d'un compte rendu médical :
        <texte>
        %s
        </texte>

        Liste les actes médicaux (interventions, gestes techniques, examens invasifs) réalisés pendant ce séjour.
        Décris chaque acte en une phrase courte avec des termes médicaux français standard :
        la nature du geste, l'organe ou le vaisseau traité, le matériel posé et la voie d'abord s'ils sont précisés.
        Écris un acte par ligne, le plus important en premier.
        Ne cite ni code, ni diagnostic, ni médicament. N'inclus pas un acte seulement envisagé ou non réalisé.
        Si aucun acte n'est identifiable, réponds AUCUN.
        Aucune explication.
    """;

    private Prompts() {}

    // промпт выбора кодов из кандидатов (LlmMatcher)
    public static String forNomenclature(Nomenclature nomenclature) {
        return switch (nomenclature) {
            case CCAM -> CCAM;
            case CIM10 -> CIM10;
        };
    }

    // промпт извлечения фраз для поиска кандидатов (ExtractingRetriever)
    public static String extractionFor(Nomenclature nomenclature) {
        return switch (nomenclature) {
            case CCAM -> CCAM_ACTS;
            case CIM10 -> CIM10_DIAGNOSES;
        };
    }
}
