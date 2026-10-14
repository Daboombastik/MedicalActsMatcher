package connectors.db;

import connectors.Connector;
import models.NomenclatureEntry;

import java.util.List;

public interface ConnectorDB<T, R> extends Connector<T> {
    void initSchema() throws Exception;
    void saveAll(List<R> acts) throws Exception;
    List<NomenclatureEntry> loadAll() throws Exception;
}