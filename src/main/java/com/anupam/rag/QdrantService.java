package com.anupam.rag;

import io.qdrant.client.ConditionFactory;
import io.qdrant.client.QdrantClient;
import io.qdrant.client.QdrantGrpcClient;
import io.qdrant.client.grpc.Collections.*;
import io.qdrant.client.grpc.JsonWithInt.Value;
import io.qdrant.client.grpc.Points.*;
import io.qdrant.client.grpc.Common.Filter;
import lombok.Setter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import static io.qdrant.client.QueryFactory.nearest;

public class QdrantService {
    private static final Logger LOG = LoggerFactory.getLogger(QdrantService.class);
    static final String ITEMS_COLLECTION = "policy";
    private static final String SOURCE_FIELD = "source";
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(120);
    private static final int RRF_K = 60;
    private final Path configPath;
    /**
     * -- SETTER --
     * Minimum cosine score for dense matches; null disables the cutoff.
     */
    @Setter
    private volatile Float denseScoreThreshold;

    public QdrantService() {
        this(Path.of(".env"));
    }

    QdrantService(Path configPath) {
        this.configPath = configPath;
    }

    /**
     * Reads QDRANT_API_KEY from .env in the working directory. The caller must close the client.
     * Client creation does not check connectivity.
     */
    public QdrantClient connect(String host, int port, boolean useTls) {
        Properties properties = new Properties();
        try (Reader reader = Files.newBufferedReader(configPath, StandardCharsets.UTF_8)) {
            properties.load(reader);
        } catch (IOException e) {
            throw new UncheckedIOException("Unable to read Qdrant configuration from " + configPath, e);
        }

        String apiKey = properties.getProperty("QDRANT_API_KEY");
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("QDRANT_API_KEY must be set in " + configPath);
        }
        return new QdrantClient(
                QdrantGrpcClient.newBuilder(host, port, useTls)
                        .withApiKey(apiKey.trim())
                        .build());
    }

    public int populateItems(QdrantClient client) throws ExecutionException, InterruptedException {
        LOG.info("Populating default menu items into {}", ITEMS_COLLECTION);
        ensureCollection(client);
        int count = upsert(client, MenuItems.points());
        LOG.info("Upserted {} default menu items", count);
        return count;
    }

    /**
     * Extracts text page by page, splits it into chunks and upserts them. Chunks previously stored for the same
     * filename are deleted first, so re-uploading a shorter document leaves no stale chunks.
     */
    public int populateDocument(QdrantClient client, String filename, byte[] content, int chunkSize)
            throws ExecutionException, InterruptedException, IOException {
        LOG.info("Populating document '{}' ({} bytes) with chunkSize={}", filename, content.length, chunkSize);
        List<DocumentChunker.Chunk> chunks =
                DocumentChunker.chunk(DocumentChunker.extractPages(filename, content), chunkSize);
        if (chunks.isEmpty()) {
            LOG.warn("No text extracted from '{}'", filename);
            throw new IllegalArgumentException("No text could be extracted from " + filename);
        }
        LOG.debug("Split '{}' into {} chunks", filename, chunks.size());
        ensureCollection(client);
        deleteDocumentChunks(client, filename);
        UUID documentId = UUID.nameUUIDFromBytes(filename.getBytes(StandardCharsets.UTF_8));
        int count = upsert(client, MenuItems.documentPoints(filename, documentId, chunks));
        LOG.info("Upserted {} chunks from '{}'", count, filename);
        return count;
    }

    private void deleteDocumentChunks(QdrantClient client, String filename)
            throws ExecutionException, InterruptedException {
        Filter filter = Filter.newBuilder()
                .addMust(ConditionFactory.matchKeyword("source", filename))
                .build();
        UpdateResult result = client.deleteAsync(ITEMS_COLLECTION, filter, REQUEST_TIMEOUT).get();
        if (result.getStatus() != UpdateStatus.Completed) {
            throw new IllegalStateException("Qdrant did not complete the delete of previous chunks for " + filename);
        }
    }

    /**
     * Hybrid retrieval (dense and BM25, fused with reciprocal-rank fusion) returning payload fields
     * needed for grounded answers. Chunks stored before document metadata existed have null documentId and page.
     */
    public List<RetrievedChunk> retrieve(QdrantClient client, String queryText, int limit)
            throws ExecutionException, InterruptedException {
        int candidates = Math.max(limit, 1) * 3;
        List<ScoredPoint> dense = searchItems(client, queryText, candidates);
        List<ScoredPoint> sparse = searchItemsBm25(client, queryText, candidates);

        Map<String, Double> fused = new LinkedHashMap<>();
        Map<String, ScoredPoint> byId = new HashMap<>();
        for (List<ScoredPoint> ranked : List.of(dense, sparse)) {
            for (int rank = 0; rank < ranked.size(); rank++) {
                ScoredPoint point = ranked.get(rank);
                String key = point.getId().toString();
                fused.merge(key, 1.0 / (RRF_K + rank + 1), Double::sum);
                byId.putIfAbsent(key, point);
            }
        }
        return fused.entrySet().stream()
                .sorted(Map.Entry.<String, Double>comparingByValue().reversed())
                .limit(limit)
                .map(entry -> toRetrievedChunk(byId.get(entry.getKey()), entry.getValue()))
                .toList();
    }

    /**
     * Hybrid retrieval fused by Qdrant itself (see {@link QdrantNativeHybridSearch}). Same output shape as
     * {@link #retrieve}, so callers can switch between the two with {@code qdrant.hybrid-mode}.
     */
    public List<RetrievedChunk> retrieveNative(QdrantClient client, String queryText, int limit)
            throws ExecutionException, InterruptedException {
        return QdrantNativeHybridSearch.search(client, queryText, limit, denseScoreThreshold).stream()
                .map(point -> toRetrievedChunk(point, point.getScore()))
                .toList();
    }

    static RetrievedChunk toRetrievedChunk(ScoredPoint point, double score) {
        Map<String, Value> payload = point.getPayloadMap();
        String text = stringValue(payload.get("description"));
        String filename = stringValue(payload.get("source"));
        if (filename == null) {
            filename = stringValue(payload.get("item_name"));
        }
        Value page = payload.get("page");
        return new RetrievedChunk(
                stringValue(payload.get("document_id")),
                filename,
                page != null && page.hasIntegerValue() ? (int) page.getIntegerValue() : null,
                text == null ? "" : text,
                score);
    }

    private static String stringValue(Value value) {
        return value != null && value.hasStringValue() ? value.getStringValue() : null;
    }

    private int upsert(QdrantClient client, List<PointStruct> points) throws ExecutionException, InterruptedException {
        if (client.upsertAsync(ITEMS_COLLECTION, points, REQUEST_TIMEOUT).get().getStatus()
                != UpdateStatus.Completed) {
            throw new IllegalStateException("Qdrant did not complete the items upsert");
        }
        return points.size();
    }

    private void ensureCollection(QdrantClient client) throws ExecutionException, InterruptedException {
        SparseVectorConfig sparseConfig = SparseVectorConfig.newBuilder()
                .putMap(MenuItems.SPARSE_VECTOR,
                        SparseVectorParams.newBuilder().setModifier(Modifier.Idf).build())
                .build();
        if (!client.collectionExistsAsync(ITEMS_COLLECTION, REQUEST_TIMEOUT).get()) {
            LOG.info("Collection {} not found; creating it", ITEMS_COLLECTION);
            VectorParams params = VectorParams.newBuilder()
                    .setSize(384)
                    .setDistance(Distance.Cosine)
                    .build();
            CreateCollection request = CreateCollection.newBuilder()
                    .setCollectionName(ITEMS_COLLECTION)
                    .setVectorsConfig(VectorsConfig.newBuilder().setParams(params))
                    .setSparseVectorsConfig(sparseConfig)
                    .build();
            if (!client.createCollectionAsync(request, REQUEST_TIMEOUT).get().getResult()) {
                throw new IllegalStateException("Qdrant did not create the items_hybrid collection");
            }
        }

        CollectionInfo info = client.getCollectionInfoAsync(ITEMS_COLLECTION, REQUEST_TIMEOUT).get();
        CollectionParams params = info.getConfig().getParams();
        validateItemsConfig(params.getVectorsConfig());
        validateSparseConfig(params.getSparseVectorsConfig());

        PayloadSchemaInfo index = info.getPayloadSchemaMap().get(MenuItems.VEGETARIAN_FIELD);
        if (index == null) {
            LOG.info("Creating payload index for {}", MenuItems.VEGETARIAN_FIELD);
            if (client.createPayloadIndexAsync(ITEMS_COLLECTION, MenuItems.VEGETARIAN_FIELD,
                    PayloadSchemaType.Bool, null, true, null, REQUEST_TIMEOUT).get().getStatus()
                    != UpdateStatus.Completed) {
                throw new IllegalStateException("Qdrant did not create the vegetarian payload index");
            }
        } else if (index.getDataType() != PayloadSchemaType.Bool) {
            throw new IllegalStateException("The is_vegetarian payload index must have boolean type");
        }

        // Required for filtering delete by document source; Qdrant rejects filters on unindexed fields.
        if (!info.getPayloadSchemaMap().containsKey(SOURCE_FIELD)) {
            LOG.info("Creating payload index for {}", SOURCE_FIELD);
            if (client.createPayloadIndexAsync(ITEMS_COLLECTION, SOURCE_FIELD,
                    PayloadSchemaType.Keyword, null, true, null, REQUEST_TIMEOUT).get().getStatus()
                    != UpdateStatus.Completed) {
                throw new IllegalStateException("Qdrant did not create the source payload index");
            }
        }
    }

    public List<ScoredPoint> searchItems(QdrantClient client, String queryText, int limit)
            throws ExecutionException, InterruptedException {
        return client.queryAsync(buildSearchQuery(queryText, limit, denseScoreThreshold), REQUEST_TIMEOUT).get();
    }

    public List<ScoredPoint> searchItemsBm25(QdrantClient client, String queryText, int limit)
            throws ExecutionException, InterruptedException {
        return client.queryAsync(buildBm25SearchQuery(queryText, limit), REQUEST_TIMEOUT).get();
    }

    public SearchResponse search(QdrantClient client, String queryText, int limit)
            throws ExecutionException, InterruptedException {
        LOG.debug("Searching for '{}' with limit {}", queryText, limit);
        return SearchResponse.fromPoints(queryText, searchItems(client, queryText, limit),
                searchItemsBm25(client, queryText, limit), limit);
    }

    static QueryPoints buildSearchQuery(String queryText, int limit) {
        return buildSearchQuery(queryText, limit, null);
    }

    static QueryPoints buildSearchQuery(String queryText, int limit, Float scoreThreshold) {
        return buildSearchQuery(queryText, limit, MenuItems.MODEL, null, scoreThreshold);
    }

    static QueryPoints buildBm25SearchQuery(String queryText, int limit) {
        return buildSearchQuery(queryText, limit, MenuItems.SPARSE_MODEL, MenuItems.SPARSE_VECTOR, null);
    }

    private static QueryPoints buildSearchQuery(String queryText, int limit, String model, String vectorName,
            Float scoreThreshold) {
        if (queryText == null || queryText.isBlank()) {
            throw new IllegalArgumentException("Search query must not be blank");
        }
        if (limit <= 0) {
            throw new IllegalArgumentException("Search limit must be positive");
        }
        QueryPoints.Builder query = QueryPoints.newBuilder()
                .setCollectionName(ITEMS_COLLECTION)
                .setQuery(nearest(Document.newBuilder()
                        .setText(queryText)
                        .setModel(model)
                        .build()))
                .setWithPayload(WithPayloadSelector.newBuilder().setEnable(true).build())
                .setLimit(limit);
        if (scoreThreshold != null) {
            query.setScoreThreshold(scoreThreshold);
        }
        if (vectorName != null) {
            query.setUsing(vectorName);
        }
        return query.build();
    }

    static void validateItemsConfig(VectorsConfig config) {
        if (!config.hasParams() || config.getParams().getSize() != 384
                || config.getParams().getDistance() != Distance.Cosine) {
            throw new IllegalStateException(
                    "The items_hybrid collection must have one unnamed 384-dimensional cosine vector");
        }
    }

    static void validateSparseConfig(SparseVectorConfig config) {
        SparseVectorParams sparse = config.getMapMap().get(MenuItems.SPARSE_VECTOR);
        if (sparse == null || !sparse.hasModifier() || sparse.getModifier() != Modifier.Idf) {
            throw new IllegalStateException("The bm25 sparse vector must use the IDF modifier");
        }
    }
}
