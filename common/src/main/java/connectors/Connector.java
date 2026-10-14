package connectors;

public interface Connector<T> {
    T connect() throws Exception;
    void close() throws Exception;
}