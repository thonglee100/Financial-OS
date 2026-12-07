package com.example

import com.example.data.AbcSampleDataset
import com.example.data.XlsxSpreadsheetReader
import com.example.engine.FinancialEngine
import com.example.model.CompanyProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class XlsxAndClearWorkspaceTest {

    @Test
    fun parsesMultiSheetXlsxWithSharedStringsAndSparseColumns() {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zip ->
            zip.putNextEntry(ZipEntry("xl/sharedStrings.xml"))
            zip.write(
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" count="4" uniqueCount="4">
                  <si><t>Customer</t></si>
                  <si><t>AmountMillion</t></si>
                  <si><t>Saigon Co.op</t></si>
                  <si><t>SKU-BEV-01</t></si>
                </sst>
                """.trimIndent().toByteArray(Charsets.UTF_8)
            )
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("xl/_rels/workbook.xml.rels"))
            zip.write(
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                  <Relationship Id="rId1" Target="worksheets/sheet1.xml"/>
                  <Relationship Id="rId2" Target="worksheets/sheet2.xml"/>
                </Relationships>
                """.trimIndent().toByteArray(Charsets.UTF_8)
            )
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("xl/workbook.xml"))
            zip.write(
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
                  <sheets>
                    <sheet name="Receivables" sheetId="1" r:id="rId1"/>
                    <sheet name="Inventory" sheetId="2" r:id="rId2"/>
                  </sheets>
                </workbook>
                """.trimIndent().toByteArray(Charsets.UTF_8)
            )
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("xl/worksheets/sheet1.xml"))
            zip.write(
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
                  <sheetData>
                    <row r="1">
                      <c r="A1" t="s"><v>0</v></c>
                      <c r="C1" t="s"><v>1</v></c>
                    </row>
                    <row r="2">
                      <c r="A2" t="s"><v>2</v></c>
                      <c r="C2"><v>1450</v></c>
                    </row>
                  </sheetData>
                </worksheet>
                """.trimIndent().toByteArray(Charsets.UTF_8)
            )
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("xl/worksheets/sheet2.xml"))
            zip.write(
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
                  <sheetData>
                    <row r="1">
                      <c r="A1" t="s"><v>3</v></c>
                      <c r="B1" t="inlineStr"><is><t>Beverage Batch</t></is></c>
                      <c r="C1"><v>820</v></c>
                    </row>
                  </sheetData>
                </worksheet>
                """.trimIndent().toByteArray(Charsets.UTF_8)
            )
            zip.closeEntry()
        }

        val parsed = XlsxSpreadsheetReader.extractWorkbookText(baos.toByteArray().inputStream())
        assertTrue(parsed.contains("=== SHEET: Receivables ==="))
        assertTrue(parsed.contains("Customer |  | AmountMillion"))
        assertTrue(parsed.contains("Saigon Co.op |  | 1450"))
        assertTrue(parsed.contains("=== SHEET: Inventory ==="))
        assertTrue(parsed.contains("SKU-BEV-01 | Beverage Batch | 820"))
    }

    @Test
    fun clearedWorkspaceProducesZeroedFinancialEngineMetrics() {
        val clearedProfile = CompanyProfile(
            companyName = "My SME",
            industry = "Trading",
            annualRevenueMillion = 0.0,
            grossMarginPct = 0.0,
            ebitdaMillion = 0.0,
            seeded = false
        )
        val metrics = FinancialEngine.computeMetrics(
            profile = clearedProfile,
            accounts = emptyList(),
            transactions = emptyList(),
            invoicesBills = emptyList(),
            inventoryItems = emptyList(),
            loans = emptyList(),
        )
        assertEquals(0.0, metrics.annualRevenueMillion, 0.01)
        assertEquals(0.0, metrics.cashPositionMillion, 0.01)
        assertEquals(0.0, metrics.totalArMillion, 0.01)
        assertEquals(0.0, metrics.totalApMillion, 0.01)
        assertEquals(0.0, metrics.totalInventoryMillion, 0.01)
        assertEquals(0.0, metrics.totalDebtMillion, 0.01)
        assertEquals(0, metrics.cccDays)
    }

    @Test
    fun prebuiltSampleDatasetTotalsMatchMasterSpec() {
        assertEquals(60000.0, AbcSampleDataset.ANNUAL_REVENUE_MILLION, 0.01)
        assertEquals(2500.0, AbcSampleDataset.bankAccounts.sumOf { it.balanceMillion }, 0.01)
        assertEquals(8000.0, AbcSampleDataset.invoicesBills.filter { it.ledgerType == "AR" }.sumOf { it.totalMillion - it.paidMillion }, 0.01)
        assertEquals(7000.0, AbcSampleDataset.invoicesBills.filter { it.ledgerType == "AP" }.sumOf { it.totalMillion - it.paidMillion }, 0.01)
        assertEquals(10000.0, AbcSampleDataset.inventoryItems.sumOf { it.valueMillion }, 0.01)
        assertEquals(8000.0, AbcSampleDataset.loans.sumOf { it.outstandingMillion }, 0.01)
    }
}
