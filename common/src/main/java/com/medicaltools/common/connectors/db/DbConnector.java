package com.medicaltools.common.connectors.db;

import java.util.List;

// хранилище записей типа T; соединение (если оно есть) живёт внутри реализации.
// операции, специфичные для конкретной сущности, — в под-интерфейсах (см. NomenclatureDbConnector)
public interface DbConnector<T> extends AutoCloseable {
    void initSchema();
    void saveAll(List<T> entries);
    List<T> findAll();

    @Override
    void close();
}
