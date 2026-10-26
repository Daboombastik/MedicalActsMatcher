package com.medicaltools.common.prompt;

public class Prompts {
    public static final String DEFAULT = """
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
}
