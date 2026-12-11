package cn.aiplatform.systemmanagement.internal.notice.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cn.aiplatform.shared.error.BusinessException;
import cn.aiplatform.systemmanagement.internal.notice.application.NoticeStore.BodyFormat;
import org.junit.jupiter.api.Test;

/** 富文本格式与旧纯文本契约的边界。 */
class NoticeBodyTest {
  @Test
  void keepsLegacyTextLiteral() {
    var body = NoticeBody.validate(null, "原文：<b>文本</b>\n下一段", null);
    assertEquals(BodyFormat.TEXT, body.format());
    assertEquals("原文：<b>文本</b>\n下一段", body.text());
    assertNull(body.html());
  }

  @Test
  void keepsApprovedFormattingAndProducesPlainText() {
    var body =
        NoticeBody.validate(
            BodyFormat.RICH_HTML,
            null,
            """
            <h2 style="color:red">维护通知</h2><p><strong>范围</strong>
            <img>
            <a href="https://example.com" target="_blank">说明</a>
            <a href="http://example.com">旧地址</a></p>
            """);
    assertEquals("维护通知 范围 说明 旧地址", body.text());
    assertTrue(body.html().contains("<strong>范围</strong>"));
    assertTrue(body.html().contains("https://example.com"));
    assertTrue(body.html().contains("noopener"));
    assertTrue(body.html().contains("noreferrer"));
    assertFalse(body.html().contains("<img"));
    assertFalse(body.html().contains("style="));
    assertTrue(body.html().contains("href=\"http://example.com\""));
  }

  @Test
  void allowsExternalImagesAndKeepsOnlyTheIdForPrivateImages() {
    String id = "1eb30447-59ca-435c-8b08-8ea29306579d";
    var body =
        NoticeBody.validate(
            BodyFormat.RICH_HTML,
            null,
            "<img src=\"http://intranet/p.png\" alt=\"说明\"><img alt=\"附件图\" data-file-id=\""
                + id
                + "\" src=\"/api/v1/me/files/not-private/content\">");
    assertEquals("说明 附件图", body.text());
    assertEquals(java.util.Set.of(id), NoticeBody.imageIds(body.html()));
    assertTrue(body.html().contains("http://intranet/p.png"));
    assertFalse(body.html().contains("not-private"));
  }

  @Test
  void rejectsEmptyOrOversizedContent() {
    assertThrows(
        BusinessException.class,
        () -> NoticeBody.validate(BodyFormat.RICH_HTML, null, "<p><br></p>"));
    assertThrows(
        BusinessException.class,
        () -> NoticeBody.validate(BodyFormat.RICH_HTML, null, "<p>" + "字".repeat(5001) + "</p>"));
    assertThrows(
        BusinessException.class,
        () -> NoticeBody.validate(BodyFormat.RICH_HTML, null, "<p>" + "字".repeat(11000) + "</p>"));
  }
}
