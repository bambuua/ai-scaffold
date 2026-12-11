package cn.aiplatform.systemmanagement.internal.notice.application;

import cn.aiplatform.shared.error.BusinessException;
import cn.aiplatform.shared.error.CommonCode;
import cn.aiplatform.systemmanagement.internal.notice.application.NoticeStore.BodyFormat;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.jsoup.Jsoup;
import org.owasp.html.HtmlPolicyBuilder;
import org.owasp.html.PolicyFactory;

/** 通知正文的服务端格式契约，预览和收件端读取同一清洗产物。 */
record NoticeBody(BodyFormat format, String text, String html, int imageCount) {
  private static final int MAX_TEXT = 5000;
  private static final int MAX_HTML_BYTES = 32 * 1024;
  private static final PolicyFactory POLICY =
      new HtmlPolicyBuilder()
          .allowElements(
              "p",
              "br",
              "h2",
              "h3",
              "strong",
              "b",
              "em",
              "i",
              "u",
              "ol",
              "ul",
              "li",
              "blockquote",
              "a",
              "img")
          .allowUrlProtocols("http", "https")
          .allowWithoutAttributes("img")
          .allowAttributes("href")
          .matching(Pattern.compile("^https?://[^/\\s]+\\S*$", Pattern.CASE_INSENSITIVE))
          .onElements("a")
          .allowAttributes("src")
          .matching(Pattern.compile("^https?://[^/\\s]+\\S*$", Pattern.CASE_INSENSITIVE))
          .onElements("img")
          .allowAttributes("data-file-id")
          .matching(Pattern.compile("(?i)^[a-f0-9]{8}(-[a-f0-9]{4}){3}-[a-f0-9]{12}$"))
          .onElements("img")
          .allowAttributes("alt")
          .onElements("img")
          .allowAttributes("target")
          .matching(Pattern.compile("^_blank$"))
          .onElements("a")
          .requireRelsOnLinks("noopener", "noreferrer")
          .toFactory();

  /**
   * @param format 明确选择的格式，省略表示旧纯文本请求
   * @param body 纯文本正文
   * @param html 待清洗的富文本正文
   * @return 可持久化的正文和旧客户端纯文本回退
   */
  static NoticeBody validate(BodyFormat format, String body, String html) {
    if (format != BodyFormat.RICH_HTML) {
      requireText(body);
      return new NoticeBody(BodyFormat.TEXT, body, null, 0);
    }
    requireHtmlSize(html);
    String clean = POLICY.sanitize(html);
    requireHtmlSize(clean);
    var document = Jsoup.parseBodyFragment(clean);
    document.outputSettings().prettyPrint(false);
    var images = document.select("img");
    if (images.size() > 10)
      throw new BusinessException(CommonCode.VALIDATION_ERROR, "正文最多插入 10 张图片");
    for (var image : images) {
      if (image.hasAttr("data-file-id")) image.removeAttr("src");
      else if (!image.hasAttr("src")) {
        image.remove();
        continue;
      }
      if (image.attr("alt").isBlank() || image.attr("alt").length() > 180)
        throw new BusinessException(CommonCode.VALIDATION_ERROR, "每张图片须填写 1—180 字的替代文字");
    }
    clean = document.body().html();
    requireHtmlSize(clean);
    String text = document.body().text();
    if (text.isBlank())
      text = document.select("img").eachAttr("alt").stream().collect(Collectors.joining(" "));
    requireText(text);
    return new NoticeBody(format, text, clean, document.select("img").size());
  }

  /**
   * @param html 已清洗的正文
   * @return 正文内已登记的平台图片标识
   */
  static Set<String> imageIds(String html) {
    if (html == null) return Set.of();
    return Set.copyOf(
        Jsoup.parseBodyFragment(html).select("img[data-file-id]").eachAttr("data-file-id"));
  }

  private static void requireText(String text) {
    if (text == null || text.isBlank() || text.length() > MAX_TEXT)
      throw new BusinessException(CommonCode.VALIDATION_ERROR, "正文必须包含 1—5000 字");
  }

  private static void requireHtmlSize(String html) {
    if (html == null
        || html.length() > MAX_HTML_BYTES
        || html.getBytes(StandardCharsets.UTF_8).length > MAX_HTML_BYTES)
      throw new BusinessException(CommonCode.VALIDATION_ERROR, "富文本正文不能超过 32 KiB");
  }
}
