package connectors.db;

import connectors.Connector;
import models.NomenclatureEntry;

import java.util.List;

public interface ConnectorDB<T> extends Connector<T> {
    void initSchema() throws Exception;
    void saveAll(List<NomenclatureEntry> acts) throws Exception;
    List<NomenclatureEntry> loadAll() throws Exception;
}