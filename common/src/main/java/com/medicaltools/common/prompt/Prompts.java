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

    // проход по всему тексту (если проблем не выписано): все подходящие коды; DP/DAS не выделяем — диагноз выбирает врач
    public static final String CIM10 = """
    Tu es un expert en codage des diagnostics CIM-10.

        Voici un texte médical :
        <texte>
        %s
        </texte>

        Voici une liste de candidats de la nomenclature CIM-10 :
        <candidats>
        %s
        </candidats>

        Réponds UNIQUEMENT avec les codes CIM-10 des candidats qui correspondent aux problèmes de santé écrits dans le texte,
        un code par ligne, sans libellé. N'utilise aucun code absent de la liste des candidats.
        Ne code ni un problème absent du texte, ni un diagnostic seulement suspecté, nié ou écarté.
        Si aucun candidat ne correspond, réponds AUCUN.
        Aucune explication. Uniquement les codes.
    """;

    // выбор кодов для одной выписанной проблемы (PerItemPipeline): у каждой проблемы свои кандидаты,
    // поэтому до модели доходят и коды, которые в общем списке были бы за пределами topK.
    // Несколько кодов: подсказка врачу, выбирает он. Три %s: текст документа, проблема, кандидаты "code|libellé [синонимы]"
    public static final String CIM10_ITEM = """
    Tu es un expert en codage des diagnostics CIM-10.

        Voici un texte médical :
        <texte>
        %s
        </texte>

        Problème à coder : %s

        Voici une liste de candidats (code|libellé, entre crochets d'autres termes désignant le même code) :
        <candidats>
        %s
        </candidats>

        Donne les codes des candidats qui conviennent à ce problème (au plus 3), du plus adapté au moins adapté.
        Un code convient s'il désigne la même nature de problème et la même localisation que le texte.
        N'en donne aucun qui décrive une autre lésion, une autre localisation ou une gravité supérieure à ce qui est écrit.
        Si aucun candidat ne convient, réponds AUCUN.
        Un code par ligne, sans libellé ni explication.
    """;

    // шаг перед поиском кандидатов CIM-10: модель выписывает проблемы словами текста, по каждой ищем кандидатов отдельно.
    // Эмбеддинг всего текста тянет к операции, а не к диагнозам; один %s — текст документа.
    // Только то, что написано: правило "назови болезнь, а не поражение" превращало гематому в выдуманный перелом (S02.81),
    // правило "назови класс длительного лечения" выдумывало лечение ("anti-inflammatoires hépatiques").
    // Акты и лекарства не выписываем: им подбирались бессмысленные Z-коды
    // Конкретных болезней в примерах нет: phi4-mini выдавала пример за диагноз пациента.
    // Слов "CIM-10"/"codage" нет: qwen3-instruct на них начинала бесконечно перечислять коды
    public static final String CIM10_DIAGNOSES = """
    Tu es un médecin expert.

        Voici un texte médical :
        <texte>
        %s
        </texte>

        Liste chaque problème de santé du patient écrit dans le texte : maladies, lésions, symptômes,
        circonstances d'un traumatisme.
        Un acte, une intervention, un examen ou un médicament n'est pas un problème : ne le liste pas ;
        nomme seulement la maladie qu'il traite, si elle est écrite.
        Reprends ce qui est écrit, sans l'interpréter : ne transforme pas un problème en un autre
        et n'ajoute aucun problème absent du texte.
        Écris les abréviations médicales en toutes lettres, selon le contexte.
        Un problème par ligne, en français médical standard, sans code.
        N'inclus pas un diagnostic seulement suspecté, nié ou écarté.
        Si aucun problème n'est écrit, réponds AUCUN.
        Aucune explication.
    """;

    // извлечение для режима "выбирает врач" (SuggestingPipeline): проблема как в тексте (её видит врач) и, через "|",
    // её интитулé в терминах классификации — только для поиска. Один запрос вместо извлечения + переформулировки
    // по проблеме. Зачем интитулé: bge-m3 на словах врача искала по созвучию ("coronaire moyenne" → otite moyenne).
    // Один %s — текст документа
    public static final String CIM10_PROBLEMS = """
    Tu es un médecin expert en terminologie médicale.

        Voici un texte médical :
        <texte>
        %s
        </texte>

        Liste chaque problème de santé du patient écrit dans le texte : maladies, lésions, symptômes,
        circonstances d'un traumatisme.
        Un acte, une intervention, un examen ou un médicament n'est pas un problème : ne le liste pas ;
        nomme seulement la maladie qu'il traite, si elle est écrite.
        N'ajoute aucun problème absent du texte. N'inclus pas un diagnostic seulement suspecté, nié ou écarté.

        Pour chaque problème, écris une ligne au format :
        problème tel qu'écrit dans le texte | intitulé médical standard de ce problème
        L'intitulé désigne le même problème avec le terme d'une classification des maladies :
        nature de la maladie ou de la lésion, puis localisation, abréviations développées selon le contexte,
        sans l'aggraver ni le remplacer par une autre maladie.
        L'intitulé est court, quelques mots, sans parenthèses, sans commentaire ni degré de gravité supposé.
        Une ligne par problème, sans code. Si aucun problème n'est écrit, réponds AUCUN.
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
