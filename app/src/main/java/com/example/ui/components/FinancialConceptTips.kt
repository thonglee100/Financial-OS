package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.i18n.AppLanguage
import com.example.ui.theme.CyanInfo
import com.example.ui.theme.CyanMutedBg
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldMutedBg
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.IvoryText
import com.example.ui.theme.OnEmerald
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateContainer
import com.example.ui.theme.SlateElevated
import com.example.ui.theme.SlateTextSecondary
import com.example.ui.theme.TabularCompactStyle

enum class FinancialConcept {
    DSO,
    DIO,
    DPO,
    CCC,
    EBITDA,
    WORKING_CAPITAL,
    GROSS_MARGIN,
    HEALTH_SCORE,
    YTD,
    INVENTORY_TURNOVER,
    DEBT_LEVERAGE,
}

data class FinancialConceptSpec(
    val code: String,
    val titleVi: String,
    val titleEn: String,
    val summaryVi: String,
    val summaryEn: String,
    val formulaVi: String,
    val formulaEn: String,
    val benchmarkVi: String,
    val benchmarkEn: String,
    val tipsVi: List<String>,
    val tipsEn: List<String>,
)

fun FinancialConcept.spec(): FinancialConceptSpec = when (this) {
    FinancialConcept.DSO -> FinancialConceptSpec(
        code = "DSO",
        titleVi = "DSO — Số ngày thu hồi công nợ phải thu",
        titleEn = "DSO — Days Sales Outstanding",
        summaryVi = "Đo lường số ngày trung bình doanh nghiệp mất để thu được tiền mặt sau khi xuất hóa đơn bán hàng. DSO càng thấp, tiền về tài khoản càng nhanh và giảm rủi ro nợ xấu.",
        summaryEn = "Measures the average number of days required to collect cash after a credit sale. Lower DSO accelerates cash inflows and reduces bad-debt exposure.",
        formulaVi = "DSO = (Phải thu bình quân ÷ Doanh thu năm) × 365 ngày",
        formulaEn = "DSO = (Average AR ÷ Annual Revenue) × 365 days",
        benchmarkVi = "Ngưỡng tốt SME phân phối/FMCG: 25 – 40 ngày (trên 50 ngày cần siết thu nợ).",
        benchmarkEn = "Healthy FMCG/distribution SME range: 25–40 days (>50 days signals collection lag).",
        tipsVi = listOf(
            "Áp dụng chiết khấu thanh toán sớm 1%–1.5% nếu khách trả trong 7–10 ngày.",
            "Rà soát nhóm nợ quá hạn >30 ngày trước tiên và khóa hạn mức giao hàng mới cho khách trễ hạn.",
            "Tự động nhắc nợ qua Zalo OA / Email trước hạn 5 ngày kèm đối chiếu công nợ định kỳ."
        ),
        tipsEn = listOf(
            "Offer a 1%–1.5% early-settlement discount for invoices paid within 7–10 days.",
            "Prioritize >30-day overdue accounts and freeze new credit shipments for chronic late payers.",
            "Automate pre-due reminders 5 days ahead with reconciled statements."
        )
    )

    FinancialConcept.DIO -> FinancialConceptSpec(
        code = "DIO",
        titleVi = "DIO — Số ngày tồn kho bình quân",
        titleEn = "DIO — Days Inventory Outstanding",
        summaryVi = "Cho biết số ngày trung bình hàng hóa nằm trong kho trước khi bán ra. DIO cao đồng nghĩa vốn đang bị chôn trong kho, tăng chi phí lưu kho và nguy cơ hết hạn/giảm giá.",
        summaryEn = "Shows the average number of days inventory sits in the warehouse before being sold. High DIO traps working capital and elevates obsolescence risk.",
        formulaVi = "DIO = (Giá trị tồn kho ÷ Giá vốn hàng bán năm COGS) × 365 ngày",
        formulaEn = "DIO = (Inventory Value ÷ Annual COGS) × 365 days",
        benchmarkVi = "Ngưỡng tốt SME bán lẻ/phân phối: 30 – 45 ngày (tồn >60 ngày dễ phát sinh hàng chậm luân chuyển).",
        benchmarkEn = "Healthy distribution SME range: 30–45 days (>60 days risks slow-moving stock buildup).",
        tipsVi = listOf(
            "Tách riêng SKU tồn chậm (>60 ngày) để bán xả combo hoặc chiết khấu có kiểm soát, tránh đồng nhất giá sổ với tiền thu.",
            "Đặt hàng theo mô hình ROP (Reorder Point) dựa trên tốc độ bán 4 tuần gần nhất thay vì cảm tính.",
            "Đàm phán ký gửi hoặc trả chậm theo tiến độ bán với nhà cung cấp cho nhóm hàng mới."
        ),
        tipsEn = listOf(
            "Isolate slow-moving SKUs (>60 days) for bundled clearance while modeling net cash after discounts.",
            "Reorder using 4-week rolling velocity and Reorder Points instead of static bulk buys.",
            "Negotiate consignment or sell-through payment terms on slower product lines."
        )
    )

    FinancialConcept.DPO -> FinancialConceptSpec(
        code = "DPO",
        titleVi = "DPO — Số ngày trả nợ nhà cung cấp",
        titleEn = "DPO — Days Payable Outstanding",
        summaryVi = "Phản ánh số ngày trung bình doanh nghiệp trì hoãn thanh toán cho nhà cung cấp. Kéo dài DPO hợp lý giúp giữ tiền mặt lâu hơn như một nguồn tài trợ 0% lãi suất.",
        summaryEn = "Indicates the average number of days taken to pay suppliers. Extending DPO responsibly acts as zero-interest short-term financing.",
        formulaVi = "DPO = (Phải trả nhà cung cấp ÷ Giá vốn hàng bán năm COGS) × 365 ngày",
        formulaEn = "DPO = (Accounts Payable ÷ Annual COGS) × 365 days",
        benchmarkVi = "Ngưỡng tối ưu SME: 35 – 55 ngày, cân đối để không mất chiết khấu mua hàng hoặc uy tín cung ứng.",
        benchmarkEn = "Optimal SME target: 35–55 days without sacrificing vendor rebates or supply continuity.",
        tipsVi = listOf(
            "Thương lượng nới hạn mức thanh toán từ 30 ngày lên 45–60 ngày cho các nhà cung cấp chiến lược.",
            "Thanh toán đúng ngày đáo hạn thay vì trả sớm khi chưa được hưởng chiết khấu hấp dẫn.",
            "So sánh lợi ích giữa chiết khấu trả sớm của NCC với lãi suất vay ngân hàng hiện tại trước khi quyết định."
        ),
        tipsEn = listOf(
            "Negotiate Net 45–60 terms with strategic suppliers backed by consistent order volume.",
            "Pay on exact due dates rather than early unless an early-pay discount beats bank borrowing cost.",
            "Compare supplier early-payment discounts against your weighted bank loan rate."
        )
    )

    FinancialConcept.CCC -> FinancialConceptSpec(
        code = "CCC",
        titleVi = "CCC — Chu kỳ chuyển đổi tiền mặt",
        titleEn = "CCC — Cash Conversion Cycle",
        summaryVi = "Tổng số ngày từ lúc doanh nghiệp chi tiền mua hàng/nguyên liệu cho đến khi thu được tiền mặt từ khách hàng. CCC càng ngắn (hoặc âm) chứng tỏ hiệu quả xoay vòng vốn rất cao.",
        summaryEn = "Net days cash remains tied up between paying suppliers and collecting from customers. Shorter (or negative) CCC means stronger liquidity velocity.",
        formulaVi = "CCC = DSO + DIO − DPO",
        formulaEn = "CCC = DSO + DIO − DPO",
        benchmarkVi = "Mục tiêu khỏe: dưới 45–60 ngày; trên 75 ngày gây áp lực vay vốn lưu động cao.",
        benchmarkEn = "Healthy target: under 45–60 days; above 75 days creates heavy working-capital debt strain.",
        tipsVi = listOf(
            "Giảm đồng thời DSO (thu nợ nhanh) và DIO (giảm tồn kho chậm) sẽ giải phóng tiền mặt trực tiếp.",
            "Kết hợp kéo dài DPO thêm 10–15 ngày để rút ngắn CCC mà không cần vay thêm ngân hàng.",
            "Dùng tab Dự báo để mô phỏng ngay số tiền mặt giải phóng khi giảm CCC."
        ),
        tipsEn = listOf(
            "Combine faster AR collection (lower DSO) with leaner inventory (lower DIO) for immediate cash release.",
            "Add 10–15 days of supplier terms (higher DPO) to shrink CCC without extra bank debt.",
            "Use the Forecast tab sliders to quantify cash freed from each day cut in CCC."
        )
    )

    FinancialConcept.EBITDA -> FinancialConceptSpec(
        code = "EBITDA",
        titleVi = "EBITDA — Lợi nhuận trước lãi vay, thuế & khấu hao",
        titleEn = "EBITDA — Earnings Before Interest, Taxes, Depreciation & Amortization",
        summaryVi = "Thước đo dòng tiền hoạt động cốt lõi do kinh doanh tạo ra trước ảnh hưởng của cấu trúc nợ vay, chính sách thuế và khấu hao tài sản cố định.",
        summaryEn = "Measures core operating profitability and cash generation proxy before financing structure, tax rules, and non-cash depreciation.",
        formulaVi = "EBITDA = Lợi nhuận gộp − Chi phí vận hành (SG&A chưa gồm khấu hao)",
        formulaEn = "EBITDA = Gross Profit − Cash Operating Expenses (SG&A)",
        benchmarkVi = "Tỷ suất EBITDA tốt ngành thương mại/phân phối: 8% – 15% doanh thu; lưu ý ngưỡng chi phí lãi vay 30% EBITDA (NĐ 132/2020 & NĐ 20/2025 nếu có giao dịch liên kết).",
        benchmarkEn = "Healthy trade SME margin: 8%–15% of revenue; keep net interest well below 30% of EBITDA.",
        tipsVi = listOf(
            "Theo dõi EBITDA hàng tháng và lũy kế năm để phát hiện sớm chi phí vận hành phình to.",
            "Kiểm soát tỷ lệ Nợ vay / EBITDA dưới 3.0x nhằm giữ an toàn hạn mức tín dụng ngân hàng.",
            "Không nhầm lẫn EBITDA với tiền mặt thực tế nếu công nợ phải thu và tồn kho tăng mạnh."
        ),
        tipsEn = listOf(
            "Track Monthly and YTD EBITDA together to catch SG&A creep early.",
            "Keep Total Debt / EBITDA below 3.0x to preserve bank covenant headroom.",
            "Remember EBITDA is not cash if AR and Inventory absorb working capital."
        )
    )

    FinancialConcept.WORKING_CAPITAL -> FinancialConceptSpec(
        code = "NWC",
        titleVi = "Vốn Lưu Động Ròng (Net Working Capital)",
        titleEn = "Net Working Capital (NWC)",
        summaryVi = "Phần vốn doanh nghiệp phải tài trợ cho hoạt động kinh doanh ngắn hạn hằng ngày, chủ yếu nằm ở Phải thu và Tồn kho sau khi trừ đi Phải trả nhà cung cấp.",
        summaryEn = "Operating capital tied up in receivables and inventory minus what suppliers finance via payables.",
        formulaVi = "Vốn lưu động ròng = Phải thu (AR) + Tồn kho − Phải trả (AP)",
        formulaEn = "Net Working Capital = AR + Inventory − AP",
        benchmarkVi = "Tài sản ngắn hạn / Nợ ngắn hạn ≥ 1.3x giúp an toàn thanh khoản nhưng NWC quá lớn sẽ ngốn tiền mặt.",
        benchmarkEn = "Maintain healthy liquidity cover while avoiding bloated AR + Inventory tying up cash.",
        tipsVi = listOf(
            "Mỗi 10% giảm ở (AR + Tồn kho) giúp chuyển hóa thẳng thành tiền mặt khả dụng để trả nợ lãi cao.",
            "Đối chiếu NWC theo từng tháng so với doanh thu để đảm bảo tăng trưởng không làm cạn tiền."
        ),
        tipsEn = listOf(
            "Cutting bloated AR + Inventory converts trapped NWC directly into usable cash.",
            "Monitor NWC as a % of revenue monthly so sales growth does not trigger a cash crunch."
        )
    )

    FinancialConcept.GROSS_MARGIN -> FinancialConceptSpec(
        code = "GM%",
        titleVi = "Biên Lợi Nhuận Gộp (Gross Margin %)",
        titleEn = "Gross Margin %",
        summaryVi = "Tỷ lệ phần trăm lợi nhuận giữ lại trên mỗi đồng doanh thu sau khi trừ trực tiếp giá vốn hàng bán (COGS), quyết định dư địa trang trải chi phí vận hành và lãi vay.",
        summaryEn = "Percentage of revenue retained after direct Cost of Goods Sold (COGS) to cover overhead, interest, and profit.",
        formulaVi = "Biên LN gộp (%) = ((Doanh thu − Giá vốn COGS) ÷ Doanh thu) × 100%",
        formulaEn = "Gross Margin % = ((Revenue − COGS) ÷ Revenue) × 100%",
        benchmarkVi = "Ngành phân phối FMCG: 16% – 25%; sản xuất/thương mại chuyên sâu: 25% – 40%.",
        benchmarkEn = "FMCG distribution: 16%–25%; specialized trade/manufacturing: 25%–40%.",
        tipsVi = listOf(
            "Khi xả hàng tồn kho với chiết khấu sâu (ví dụ 15%), biên gộp thực tế giảm trực tiếp — cần tách riêng giá sổ và tiền thu ròng.",
            "Cơ cấu lại danh mục ưu tiên SKU có biên lợi nhuận cao và vòng quay nhanh."
        ),
        tipsEn = listOf(
            "Deep clearance discounts directly compress gross margin—model net proceeds vs book value explicitly.",
            "Shift product mix toward high-margin, high-velocity SKUs."
        )
    )

    FinancialConcept.HEALTH_SCORE -> FinancialConceptSpec(
        code = "SCORE",
        titleVi = "Điểm Sức Khỏe Tài Chính (0–100)",
        titleEn = "Financial Health Score (0–100)",
        summaryVi = "Chỉ số tổng hợp do Financial Engine tính từ 4 trụ cột: Dự trữ tiền mặt, Tốc độ chu kỳ CCC, Tuổi nợ quá hạn AR và Áp lực đòn bẩy nợ vay/EBITDA.",
        summaryEn = "Composite score calculated deterministically by Financial Engine from Cash buffer, CCC speed, AR overdue ratio, and Debt/EBITDA leverage.",
        formulaVi = "Điểm = Đánh giá(Tiền mặt + CCC + Nợ quá hạn + Đòn bẩy nợ)",
        formulaEn = "Score = Weighted(Cash Reserve + CCC + AR Aging + Debt Leverage)",
        benchmarkVi = "75–100: An toàn tăng trưởng | 55–74: Cần tối ưu vốn lưu động | <55: Cảnh báo thanh khoản.",
        benchmarkEn = "75–100: Healthy | 55–74: Needs working-capital tuning | <55: Liquidity alert.",
        tipsVi = listOf(
            "Xử lý ngay các hóa đơn quá hạn >30 ngày và giảm tồn kho chậm luân chuyển để tăng điểm nhanh nhất.",
            "Dùng AI CFO lập kế hoạch thu hồi vốn 60 ngày có kiểm định 6 quy tắc."
        ),
        tipsEn = listOf(
            "Clear overdue AR and slow-moving inventory first for the fastest score improvement.",
            "Ask AI CFO for a validated 60-day capital release plan."
        )
    )

    FinancialConcept.YTD -> FinancialConceptSpec(
        code = "YTD",
        titleVi = "Lũy Kế Từ Đầu Năm (YTD — Year-To-Date)",
        titleEn = "Year-To-Date (YTD) Cumulative",
        summaryVi = "Tổng hợp kết quả kinh doanh cộng dồn từ Tháng 01 của năm tài chính đến hết kỳ báo cáo đang chọn, giúp so sánh tiến độ thực tế với kế hoạch cả năm.",
        summaryEn = "Cumulative P&L performance aggregated from Month 01 of the fiscal year through the selected reporting month.",
        formulaVi = "Lũy kế T01–Tn = Tổng(Tháng 01 + Tháng 02 + ... + Tháng n)",
        formulaEn = "YTD M01–Mn = Sum(Month 01 + Month 02 + ... + Month n)",
        benchmarkVi = "Hệ thống ưu tiên số YTD trích xuất trực tiếp từ báo cáo thuế/kiểm toán; nếu báo cáo chỉ có số tháng, Engine tự động cộng dồn chuẩn xác.",
        benchmarkEn = "Uses explicit YTD columns when extracted from audited filings, or auto-accumulates monthly periods deterministically.",
        tipsVi = listOf(
            "Luôn đối chiếu đồng thời số Trong tháng (phát hiện biến động ngắn hạn) và Lũy kế năm (theo dõi mục tiêu doanh thu, thuế TNDN tạm tính).",
            "Khi nhập file PDF/Excel mới cùng tháng, hệ thống tự động cập nhật lại chuỗi YTD các tháng sau."
        ),
        tipsEn = listOf(
            "Review Monthly figures for short-term anomalies alongside YTD for annual budget and tax tracking.",
            "Re-importing a corrected month automatically recalculates subsequent auto-YTD months."
        )
    )

    FinancialConcept.INVENTORY_TURNOVER -> FinancialConceptSpec(
        code = "TURN",
        titleVi = "Vòng Quay Hàng Tồn Kho (Inventory Turnover)",
        titleEn = "Inventory Turnover Ratio",
        summaryVi = "Cho biết trong một năm doanh nghiệp bán hết và nhập mới toàn bộ kho hàng bao nhiêu lần. Hệ số càng cao cho thấy hàng bán chạy và ít đọng vốn.",
        summaryEn = "Number of times entire inventory is sold and replaced over a year. Higher turnover reflects stronger demand and capital efficiency.",
        formulaVi = "Vòng quay = Giá vốn hàng bán năm (COGS) ÷ Giá trị tồn kho",
        formulaEn = "Turnover = Annual COGS ÷ Inventory Book Value",
        benchmarkVi = "Ngành phân phối tiêu dùng nhanh (FMCG): 8x – 12x/năm (tương ứng DIO 30–45 ngày).",
        benchmarkEn = "FMCG distribution benchmark: 8x–12x/year (equivalent to 30–45 DIO days).",
        tipsVi = listOf(
            "Tập trung giải phóng những SKU có vòng quay <4x/năm hoặc tồn trên 60 ngày.",
            "Luôn tính phần bù doanh thu nếu giảm giá thanh lý để không bị hụt dòng tiền."
        ),
        tipsEn = listOf(
            "Liquidate SKUs turning below 4x/year or aging beyond 60 days.",
            "Model clearance discount impact so net cash collected stays on target."
        )
    )

    FinancialConcept.DEBT_LEVERAGE -> FinancialConceptSpec(
        code = "DEBT",
        titleVi = "Đòn Bẩy Nợ & Lãi Suất Bình Quân Gia Quyền",
        titleEn = "Debt Leverage & Weighted Interest Rate",
        summaryVi = "Đo lường tổng dư nợ vay ngân hàng, lãi suất bình quân theo tỷ trọng từng khoản vay và nghĩa vụ trả gốc + lãi hàng tháng so với khả năng tạo tiền.",
        summaryEn = "Tracks bank principal, weighted average borrowing cost across facilities, and monthly debt-service pressure.",
        formulaVi = "Lãi suất BQ = Tổng(Dư nợ i × Lãi suất i) ÷ Tổng dư nợ",
        formulaEn = "Weighted Rate = Sum(Principal i × Rate i) ÷ Total Debt",
        benchmarkVi = "Nên giữ nghĩa vụ trả nợ tháng ≤ 40% EBITDA tháng và ưu tiên tất toán khoản vay lãi suất cao trước.",
        benchmarkEn = "Keep monthly debt service ≤ 40% of monthly EBITDA and pay down highest-rate facilities first.",
        tipsVi = listOf(
            "Ưu tiên dùng tiền giải phóng từ công nợ quá hạn để trả bớt khoản vay có lãi suất cao nhất (thường >10%/năm).",
            "Theo dõi mặt bằng lãi suất điều hành NHNN và các gói tín dụng ưu đãi vốn lưu động để tái cấu trúc nợ đúng thời điểm."
        ),
        tipsEn = listOf(
            "Direct freed working capital to prepay the highest-APR credit line first.",
            "Track central bank policy rates and SME working-capital credit packages for refinancing opportunities."
        )
    )
}

@Composable
fun ConceptInfoBadge(
    concept: FinancialConcept,
    lang: AppLanguage,
    onClick: (FinancialConcept) -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = CyanInfo,
) {
    val isVi = lang == AppLanguage.VI
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = CyanMutedBg.copy(alpha = 0.7f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.45f)),
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .testTag("tip_btn_${concept.name.lowercase()}")
            .clickable { onClick(concept) }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Info,
                contentDescription = if (isVi) "Giải thích ${concept.spec().code}" else "Explain ${concept.spec().code}",
                tint = tint,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = if (isVi) "Mẹo" else "Tip",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = tint
            )
        }
    }
}

@Composable
fun CompactConceptHelpRow(
    label: String,
    concept: FinancialConcept,
    lang: AppLanguage,
    onTipClick: (FinancialConcept) -> Unit,
    modifier: Modifier = Modifier,
    labelColor: Color = SlateTextSecondary,
    trailing: @Composable (() -> Unit)? = null,
) {
    val isVi = lang == AppLanguage.VI
    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .testTag("tip_row_${concept.name.lowercase()}")
            .clickable { onTipClick(concept) }
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = labelColor
            )
            Icon(
                imageVector = Icons.Outlined.Info,
                contentDescription = if (isVi) "Xem chú thích ${concept.spec().code}" else "View tip for ${concept.spec().code}",
                tint = CyanInfo,
                modifier = Modifier.size(16.dp)
            )
        }
        if (trailing != null) {
            trailing()
        }
    }
}

@Composable
fun FinancialConceptTipDialog(
    concept: FinancialConcept,
    lang: AppLanguage,
    onDismiss: () -> Unit,
) {
    val spec = concept.spec()
    val isVi = lang == AppLanguage.VI

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SlateElevated,
        titleContentColor = IvoryText,
        textContentColor = IvoryText,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                StatusPill(
                    label = spec.code,
                    textColor = CyanInfo,
                    backgroundColor = CyanMutedBg
                )
                Text(
                    text = if (isVi) spec.titleVi else spec.titleEn,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = IvoryText
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (isVi) spec.summaryVi else spec.summaryEn,
                    style = MaterialTheme.typography.bodySmall,
                    color = IvoryText
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(SlateContainer)
                        .border(1.dp, SlateBorder, RoundedCornerShape(12.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = if (isVi) "Công thức chuẩn" else "Formula",
                        style = MaterialTheme.typography.labelMedium,
                        color = CyanInfo,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (isVi) spec.formulaVi else spec.formulaEn,
                        style = TabularCompactStyle,
                        color = IvoryText
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(EmeraldMutedBg.copy(alpha = 0.55f))
                        .border(1.dp, EmeraldPrimary.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = if (isVi) "Ngưỡng tham khảo SME" else "SME Benchmark",
                        style = MaterialTheme.typography.labelMedium,
                        color = EmeraldBright,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (isVi) spec.benchmarkVi else spec.benchmarkEn,
                        style = MaterialTheme.typography.bodySmall,
                        color = IvoryText
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Lightbulb,
                            contentDescription = null,
                            tint = EmeraldBright,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (isVi) "Tips tối ưu thực chiến" else "Practical CFO Tips",
                            style = MaterialTheme.typography.labelLarge,
                            color = EmeraldBright,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    val tips = if (isVi) spec.tipsVi else spec.tipsEn
                    tips.forEach { tip ->
                        Text(
                            text = "• $tip",
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateTextSecondary
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                modifier = Modifier.testTag("tip_dialog_close"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = EmeraldPrimary,
                    contentColor = OnEmerald
                )
            ) {
                Text(if (isVi) "Đã hiểu" else "Got it")
            }
        }
    )
}
