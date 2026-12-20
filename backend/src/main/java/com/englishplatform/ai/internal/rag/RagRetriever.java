package com.englishplatform.ai.internal.rag;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Truy xuất tài liệu RAG kết hợp điểm cosine embedding (khi có Ollama) và độ trùng khớp từ khóa
 * không dấu tiếng Việt (luôn hoạt động kể cả khi chưa tạo embedding).
 */
@Component
public class RagRetriever {

  private static final Pattern DIACRITICS = Pattern.compile("\\p{M}+");
  private static final Pattern NON_ALNUM = Pattern.compile("[^a-z0-9]+");

  public record ScoredDoc(KnowledgeDoc doc, double score) {}

  private final ObjectMapper objectMapper;

  public RagRetriever(ObjectMapper objectMapper) {
    this.objectMapper = objectMapper;
  }

  public List<ScoredDoc> retrieve(
      String question, List<KnowledgeDoc> docs, float[] queryEmbedding, int topK) {
    if (docs == null || docs.isEmpty() || topK <= 0) {
      return List.of();
    }
    Set<String> queryTokens = tokenize(question);
    List<ScoredDoc> scored = new ArrayList<>();
    for (KnowledgeDoc doc : docs) {
      double lexical = lexicalScore(queryTokens, doc.getTitle() + " " + doc.getContent());
      double cosine = 0.0;
      boolean usedVector = false;
      if (queryEmbedding != null && doc.getEmbedding() != null && !doc.getEmbedding().isBlank()) {
        float[] docVec = deserializeEmbedding(doc.getEmbedding());
        if (docVec != null && docVec.length == queryEmbedding.length) {
          cosine = Math.max(0.0, cosineSimilarity(queryEmbedding, docVec));
          usedVector = true;
        }
      }
      double finalScore = usedVector ? (0.7 * cosine + 0.3 * lexical) : lexical;
      if (finalScore > 0.0) {
        scored.add(new ScoredDoc(doc, finalScore));
      }
    }
    scored.sort(Comparator.comparingDouble(ScoredDoc::score).reversed());
    if (scored.size() > topK) {
      return List.copyOf(scored.subList(0, topK));
    }
    return List.copyOf(scored);
  }

  public String serializeEmbedding(float[] vec) {
    try {
      return objectMapper.writeValueAsString(vec);
    } catch (Exception ex) {
      return null;
    }
  }

  public float[] deserializeEmbedding(String json) {
    if (json == null || json.isBlank()) return null;
    try {
      JsonNode node = objectMapper.readTree(json);
      if (!node.isArray() || node.isEmpty()) return null;
      float[] vec = new float[node.size()];
      for (int i = 0; i < node.size(); i++) {
        vec[i] = (float) node.get(i).asDouble();
      }
      return vec;
    } catch (Exception ex) {
      return null;
    }
  }

  static double lexicalScore(Set<String> queryTokens, String docText) {
    if (queryTokens.isEmpty()) return 0.0;
    Set<String> docTokens = tokenize(docText);
    if (docTokens.isEmpty()) return 0.0;
    int hits = 0;
    for (String q : queryTokens) {
      if (docTokens.contains(q)) {
        hits++;
      }
    }
    if (hits == 0) return 0.0;
    return (double) hits / Math.sqrt((double) queryTokens.size() * Math.min(docTokens.size(), 40));
  }

  static Set<String> tokenize(String input) {
    if (input == null || input.isBlank()) return Set.of();
    String normalized =
        Normalizer.normalize(input, Normalizer.Form.NFD)
            .replace('\u0111', 'd')
            .replace('\u0110', 'D');
    normalized = DIACRITICS.matcher(normalized).replaceAll("").toLowerCase(Locale.ROOT);
    String[] parts = NON_ALNUM.split(normalized);
    Set<String> tokens = new HashSet<>();
    for (String p : parts) {
      if (p.length() >= 2) {
        tokens.add(p);
      }
    }
    return tokens;
  }

  static double cosineSimilarity(float[] a, float[] b) {
    double dot = 0.0;
    double normA = 0.0;
    double normB = 0.0;
    for (int i = 0; i < a.length; i++) {
      dot += (double) a[i] * b[i];
      normA += (double) a[i] * a[i];
      normB += (double) b[i] * b[i];
    }
    if (normA == 0.0 || normB == 0.0) return 0.0;
    return dot / (Math.sqrt(normA) * Math.sqrt(normB));
  }
}
