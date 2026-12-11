package cn.aiplatform.organization.internal.infrastructure.workbook;

import cn.aiplatform.organization.internal.application.model.ImportRow;
import cn.aiplatform.organization.internal.application.model.OrganizationView;
import cn.aiplatform.organization.internal.application.port.OrganizationWorkbook;
import cn.aiplatform.organization.internal.domain.model.OrganizationError;
import cn.aiplatform.organization.internal.domain.model.OrganizationKind;
import cn.aiplatform.shared.error.BusinessException;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

/** 使用 Apache POI 解析 XLSX；上传和解压双重限额防止文件放大。 */
@Component
public class PoiOrganizationWorkbook implements OrganizationWorkbook {
  /** 受支持的模板版本标记，变更列契约时必须升级并提供兼容策略。 */
  private static final String TEMPLATE_VERSION_PREFIX = "模板版本1；";

  /** 单工作表最多扫描的数据行数，不因空行或格式膨胀无限遍历。 */
  private static final int MAX_DATA_ROWS = 10000;

  /** 机构及部门共用的工作簿列协议，不是共用业务实体。 */
  private static final String[] HEADERS = {"编码", "名称", "所属机构编码", "上级编码", "类型", "排序", "描述"};

  /**
   * 验证文件和解压边界后解析XLSX，拒绝宏、公式与外链。
   *
   * @return 通过文件安全检查的候选导入行。
   * @param bytes 有界XLSX字节，不执行公式、宏或外链。
   */
  public List<ImportRow> parse(byte[] bytes) {
    guardZip(bytes);
    try (var wb = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
      if (wb.isMacroEnabled()
          || !wb.getExternalLinksTable().isEmpty()
          || wb.getNumberOfSheets() > 3) fail("不允许宏、外链或额外工作表");
      var note = wb.getSheet("说明");
      if (note == null || !text(note.getRow(0), 0).startsWith(TEMPLATE_VERSION_PREFIX))
        fail("模板版本缺失或不受支持，请重新下载模板");
      for (Sheet sheet : wb) {
        if (sheet.getLastRowNum() > MAX_DATA_ROWS) fail("工作表行号超出10000行范围，请移除多余空行或格式");
        // 检查全部实际单元格，不能只验证前七列而漏掉隐藏位置的公式。
        for (Row row : sheet)
          for (Cell cell : row) if (cell.getCellType() == CellType.FORMULA) fail("模板中不允许公式");
      }
      var rows = new ArrayList<ImportRow>();
      for (String name : List.of("机构", "部门")) {
        Sheet sheet = wb.getSheet(name);
        if (sheet == null) fail("模板必须包含机构和部门工作表");
        for (int c = 0; c < HEADERS.length; c++)
          if (!HEADERS[c].equals(text(sheet.getRow(0), c))) fail("模板表头不匹配");
        for (int r = 1; r <= sheet.getLastRowNum(); r++) {
          Row row = sheet.getRow(r);
          if (row == null || text(row, 0).isBlank()) {
            if (row != null && row.cellIterator().hasNext() && !empty(row)) fail("编码不能为空");
            continue;
          }
          String sort = text(row, 5);
          int order;
          try {
            order = sort.isBlank() ? 0 : Integer.parseInt(sort);
          } catch (NumberFormatException e) {
            fail("第" + (r + 1) + "行排序必须为整数");
            return List.of();
          }
          rows.add(
              new ImportRow(
                  "机构".equals(name)
                      ? OrganizationKind.INSTITUTION.name()
                      : OrganizationKind.DEPARTMENT.name(),
                  r + 1,
                  text(row, 0),
                  text(row, 1),
                  text(row, 2),
                  text(row, 3),
                  text(row, 4),
                  order,
                  text(row, 6)));
          if (rows.size() > MAX_DATA_ROWS) fail("每批最多10000行");
        }
      }
      if (rows.isEmpty()) fail("没有可导入的数据");
      return rows;
    } catch (BusinessException e) {
      throw e;
    } catch (Exception e) {
      throw new BusinessException(OrganizationError.IMPORT_INVALID, "文件无法解析，请使用XLSX模板");
    }
  }

  /**
   * 在一致读取事务中输出授权范围内的组织工作簿，文本不作为公式执行。
   *
   * @return 纯文本XLSX工作簿字节。
   * @param institutions 授权范围内的机构只读结果。
   * @param departments 当前授权范围内的部门只读投影。
   * @param institutionCodes 授权机构引用编码，可能包含未导出的上级。
   * @param departmentCodes 授权部门引用编码，可能包含未导出的上级。
   */
  public byte[] export(
      List<OrganizationView> institutions,
      List<OrganizationView> departments,
      Map<String, String> institutionCodes,
      Map<String, String> departmentCodes) {
    try (var wb = new XSSFWorkbook();
        var out = new ByteArrayOutputStream()) {
      var orgCodes = new HashMap<String, String>(institutionCodes);
      institutions.forEach(n -> orgCodes.put(n.id(), n.code()));
      var deptCodes = new HashMap<String, String>(departmentCodes);
      departments.forEach(n -> deptCodes.put(n.id(), n.code()));
      write(wb.createSheet("机构"), institutions, orgCodes, orgCodes);
      write(wb.createSheet("部门"), departments, orgCodes, deptCodes);
      var note = wb.createSheet("说明");
      note.createRow(0)
          .createCell(0)
          .setCellValue(TEMPLATE_VERSION_PREFIX + "仅新增，编码不可重复。类型使用字典编码。排序为整数。负责人和用户不在导入范围。");
      wb.write(out);
      return out.toByteArray();
    } catch (IOException e) {
      throw new IllegalStateException("工作簿输出失败", e);
    }
  }

  private void write(
      Sheet sheet,
      List<OrganizationView> values,
      Map<String, String> orgCodes,
      Map<String, String> parentCodes) {
    var header = sheet.createRow(0);
    for (int c = 0; c < HEADERS.length; c++) header.createCell(c).setCellValue(HEADERS[c]);
    int index = 1;
    for (var n : values) {
      var row = sheet.createRow(index++);
      String[] cells = {
        n.code(),
        n.name(),
        OrganizationKind.INSTITUTION.name().equals(n.kind()) ? "" : orgCodes.get(n.institutionId()),
        parentCodes.get(n.parentId()),
        n.typeCode(),
        Integer.toString(n.sortOrder()),
        n.description()
      };
      for (int c = 0; c < cells.length; c++) {
        var cell = row.createCell(c, CellType.STRING);
        cell.setCellValue(cells[c] == null ? "" : cells[c]);
      }
    }
    sheet.createFreezePane(0, 1);
    for (int c = 0; c < HEADERS.length; c++) sheet.setColumnWidth(c, c == 6 ? 16000 : 7000);
  }

  /** POI 字符串单元格不会执行公式；输入公式一律拒绝而不读取计算值。 */
  private String text(Row row, int col) {
    if (row == null) return "";
    Cell cell = row.getCell(col);
    if (cell == null) return "";
    if (cell.getCellType() == CellType.FORMULA) fail("模板中不允许公式");
    return new DataFormatter(Locale.ROOT).formatCellValue(cell).strip();
  }

  private boolean empty(Row row) {
    for (Cell cell : row) if (!new DataFormatter().formatCellValue(cell).isBlank()) return false;
    return true;
  }

  private void guardZip(byte[] bytes) {
    if (bytes.length > 10 * 1024 * 1024) fail("文件不能超过10MB");
    try (var zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
      int count = 0;
      long total = 0;
      byte[] buffer = new byte[8192];
      ZipEntry entry;
      while ((entry = zip.getNextEntry()) != null) {
        if (++count > 512) fail("文件条目过多");
        if (entry.getName().toLowerCase(Locale.ROOT).contains("vbaproject")) fail("不允许宏");
        int n;
        while ((n = zip.read(buffer)) != -1) {
          total += n;
          if (total > 50L * 1024 * 1024) fail("文件解压大小超过限制");
        }
      }
      if (count == 0) fail("文件不是有效XLSX");
    } catch (IOException e) {
      fail("文件不是有效XLSX");
    }
  }

  private static void fail(String message) {
    throw new BusinessException(OrganizationError.IMPORT_INVALID, message);
  }
}
