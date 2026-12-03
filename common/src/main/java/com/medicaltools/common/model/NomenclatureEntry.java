package com.medicaltools.common.model;

public record NomenclatureEntry(Nomenclature nomenclature, String code, String name, float[] embedding) {}
