const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_sme_001";
const BOB_UID = "bob_sme_002";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated users cannot read or write any SME data", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 1000);
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("invoices_bills").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      companyName: "Hack Co",
      industry: "Trading",
      currency: "VND",
      annualRevenueMillion: 1000,
      grossMarginPct: 15,
      ebitdaMillion: 100,
      seeded: true,
      createdAt: past,
      updatedAt: past,
    })
  );
});

test("Authenticated owner can create and update CompanyProfile; rejects ghost fields & future timestamps", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      companyName: "ABC Distribution",
      industry: "Distribution & Trading",
      currency: "VND",
      annualRevenueMillion: 60000,
      grossMarginPct: 18,
      ebitdaMillion: 4200,
      seeded: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      annualRevenueMillion: 65000,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      annualRevenueMillion: 70000,
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Cross-user isolation: Bob cannot read or write Alice's workspace", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("bank_accounts").doc("acc_vcb").set({
      userId: ALICE_UID,
      bankName: "Vietcombank SME",
      accountNumberMasked: "**** 8821",
      balanceMillion: 1650,
      accountType: "CHECKING",
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("bank_accounts").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("bank_accounts").doc("acc_vcb").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("bank_accounts").doc("acc_vcb").update({
      balanceMillion: 0,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("InboxProposal enforces PENDING creation and terminal state locking after APPROVED", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 5000);
  const propRef = aliceDb.collection("users").doc(ALICE_UID).collection("inbox_proposals").doc("prop_1");

  // Cannot create directly as APPROVED
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("inbox_proposals").doc("prop_bad").set({
      userId: ALICE_UID,
      sourceType: "PHOTO_SCAN",
      targetModule: "AP",
      direction: "OUTFLOW",
      counterparty: "Vinamilk Supply",
      referenceNo: "HD-001",
      amountMillion: 350,
      dueDaysOffset: 30,
      summary: "Restock dairy distribution",
      aiConfidence: 0.94,
      validationStatus: "VALID",
      validationNotes: "All fields verified",
      status: "APPROVED",
      createdAt: past,
      updatedAt: past,
    })
  );

  // Valid PENDING creation
  await assertSucceeds(
    propRef.set({
      userId: ALICE_UID,
      sourceType: "PHOTO_SCAN",
      targetModule: "AP",
      direction: "OUTFLOW",
      counterparty: "Vinamilk Supply",
      referenceNo: "HD-001",
      amountMillion: 350,
      dueDaysOffset: 30,
      summary: "Restock dairy distribution",
      aiConfidence: 0.94,
      validationStatus: "VALID",
      validationNotes: "All fields verified",
      status: "PENDING",
      createdAt: past,
      updatedAt: past,
    })
  );

  // Approve once succeeds
  await assertSucceeds(
    propRef.update({
      status: "APPROVED",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Subsequent mutation after terminal state must fail
  await assertFails(
    propRef.update({
      status: "REJECTED",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("FinancialEvent and AuditLog are append-only (update and delete forbidden)", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 3000);

  const eventRef = aliceDb.collection("users").doc(ALICE_UID).collection("financial_events").doc("evt_1");
  await assertSucceeds(
    eventRef.set({
      userId: ALICE_UID,
      eventType: "BILL_COMMIT",
      targetModule: "AP",
      title: "Approved HD-001",
      amountMillion: 350,
      sourceProposalId: "prop_1",
      provenance: "AI Document Scan",
      actorEmail: "cfo@abcdist.vn",
      createdAt: past,
    })
  );
  await assertFails(eventRef.update({ amountMillion: 0 }));
  await assertFails(eventRef.delete());

  const logRef = aliceDb.collection("users").doc(ALICE_UID).collection("audit_logs").doc("log_1");
  await assertSucceeds(
    logRef.set({
      userId: ALICE_UID,
      action: "EVENT_APPROVED",
      entityType: "InboxProposal",
      entityId: "prop_1",
      summary: "Approved AP bill HD-001 (350M VND)",
      actorUid: ALICE_UID,
      createdAt: past,
    })
  );
  await assertFails(logRef.update({ summary: "Tampered" }));
  await assertFails(logRef.delete());
});

test("Operational subcollections accept Kotlin-mirrored writes and queries", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 3000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("invoices_bills").doc("inv_1").set({
      userId: ALICE_UID,
      ledgerType: "AR",
      counterparty: "Saigon Co.op",
      referenceNo: "INV-2026-01",
      totalMillion: 2400,
      paidMillion: 0,
      dueDaysOffset: -20,
      status: "OVERDUE",
      provenance: "Seeded ABC Distribution",
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("inventory_items").doc("sku_1").set({
      userId: ALICE_UID,
      skuCode: "FMCG-001",
      name: "Beverage Carton 24x",
      category: "Beverages",
      quantityUnits: 12000,
      valueMillion: 3200,
      daysInStock: 75,
      annualCogsMillion: 15500,
      slowMoving: true,
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("loans").doc("loan_1").set({
      userId: ALICE_UID,
      lenderName: "BIDV Working Capital",
      facilityType: "WORKING_CAPITAL",
      principalMillion: 5000,
      outstandingMillion: 5000,
      annualInterestRatePct: 8.8,
      monthlyPaymentMillion: 185,
      nextDueDays: 12,
      status: "ACTIVE",
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("bank_transactions").doc("tx_1").set({
      userId: ALICE_UID,
      accountId: "acc_vcb",
      counterparty: "WinCommerce",
      direction: "INFLOW",
      amountMillion: 950,
      category: "AR_COLLECTION",
      reconciled: true,
      txDateMillis: Date.now() - 86400000,
      note: "Settlement batch #42",
      createdAt: past,
      updatedAt: past,
    })
  );

  // Subcollection list queries succeed for owner
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("invoices_bills").get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("inventory_items").get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("loans").get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("bank_transactions").get());
});

test("Supports PDF_IMPORT/XLSX_IMPORT proposals and WORKSPACE_CLEARED/BATCH_IMPORTED audit logs", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 3000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("inbox_proposals").doc("prop_pdf").set({
      userId: ALICE_UID,
      sourceType: "PDF_IMPORT",
      targetModule: "AR",
      direction: "INFLOW",
      counterparty: "AEON Vietnam",
      referenceNo: "INV-PDF-01",
      amountMillion: 450,
      dueDaysOffset: 15,
      summary: "Imported from PDF AR aging statement",
      aiConfidence: 0.92,
      validationStatus: "VALID",
      validationNotes: "Verified",
      status: "PENDING",
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("inbox_proposals").doc("prop_xlsx").set({
      userId: ALICE_UID,
      sourceType: "XLSX_IMPORT",
      targetModule: "INVENTORY",
      direction: "ASSET",
      counterparty: "FMCG Warehouse Batch",
      referenceNo: "SKU-XLSX-01",
      amountMillion: 320,
      dueDaysOffset: 0,
      summary: "Imported from XLSX stock sheet",
      aiConfidence: 0.9,
      validationStatus: "VALID",
      validationNotes: "Verified",
      status: "PENDING",
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("financial_events").doc("evt_batch").set({
      userId: ALICE_UID,
      eventType: "BATCH_IMPORT",
      targetModule: "AR",
      title: "Imported 3 items from report.xlsx",
      amountMillion: 1200,
      provenance: "XLSX_IMPORT",
      actorEmail: "cfo@abcdist.vn",
      createdAt: past,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("audit_logs").doc("log_clear").set({
      userId: ALICE_UID,
      action: "WORKSPACE_CLEARED",
      entityType: "CompanyProfile",
      entityId: ALICE_UID,
      summary: "Cleared workspace data for fresh import",
      actorUid: ALICE_UID,
      createdAt: past,
    })
  );
});

test("MonthlyFinancialReport enforces owner isolation, valid month/year, and immutable periodKey", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 3000);
  const reportRef = aliceDb.collection("users").doc(ALICE_UID).collection("financial_reports").doc("pnl_2026_11");

  await assertSucceeds(
    reportRef.set({
      userId: ALICE_UID,
      reportYear: 2026,
      reportMonth: 11,
      periodKey: "2026-11",
      monthlyRevenueMillion: 5200,
      monthlyCogsMillion: 4212,
      monthlyGrossProfitMillion: 988,
      monthlyGrossMarginPct: 19,
      monthlyOpexMillion: 598,
      monthlyEbitdaMillion: 390,
      monthlyNetProfitMillion: 250,
      ytdRevenueMillion: 54800,
      ytdGrossProfitMillion: 9920,
      ytdGrossMarginPct: 18.1,
      ytdEbitdaMillion: 3850,
      ytdNetProfitMillion: 2410,
      ytdSource: "COMPUTED",
      sourceFile: "KQKD_T11_2026.xlsx",
      provenance: "XLSX_IMPORT",
      createdAt: past,
      updatedAt: past,
    })
  );

  // Update monthly & YTD metrics succeeds when period keys are unchanged
  await assertSucceeds(
    reportRef.update({
      monthlyRevenueMillion: 5300,
      ytdRevenueMillion: 54900,
      ytdSource: "EXTRACTED",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Mutating immutable periodKey must fail
  await assertFails(
    reportRef.update({
      periodKey: "2026-12",
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Invalid month (13) must fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("financial_reports").doc("pnl_2026_13").set({
      userId: ALICE_UID,
      reportYear: 2026,
      reportMonth: 13,
      periodKey: "2026-13",
      monthlyRevenueMillion: 1000,
      monthlyCogsMillion: 800,
      monthlyGrossProfitMillion: 200,
      monthlyGrossMarginPct: 20,
      monthlyOpexMillion: 100,
      monthlyEbitdaMillion: 100,
      monthlyNetProfitMillion: 70,
      ytdRevenueMillion: 1000,
      ytdGrossProfitMillion: 200,
      ytdGrossMarginPct: 20,
      ytdEbitdaMillion: 100,
      ytdNetProfitMillion: 70,
      ytdSource: "COMPUTED",
      sourceFile: "bad.pdf",
      provenance: "PDF_IMPORT",
      createdAt: past,
      updatedAt: past,
    })
  );

  // Bob cannot read or delete Alice's financial reports
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("financial_reports").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("financial_reports").doc("pnl_2026_11").delete());

  // REPORT_COMMIT event succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("financial_events").doc("evt_rep_1").set({
      userId: ALICE_UID,
      eventType: "REPORT_COMMIT",
      targetModule: "REPORT",
      title: "Saved P&L 2026-11 (Monthly & YTD)",
      amountMillion: 5300,
      provenance: "XLSX_IMPORT",
      actorEmail: "cfo@abcdist.vn",
      createdAt: past,
    })
  );
});

test("AiCfoMessage persists USER and ASSISTANT turns with strict owner isolation and schema bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 2000);
  const nowMillis = Date.now();

  const userMsgRef = aliceDb.collection("users").doc(ALICE_UID).collection("ai_cfo_messages").doc("msg_u_001");
  await assertSucceeds(
    userMsgRef.set({
      userId: ALICE_UID,
      senderRole: "USER",
      text: "Lập kế hoạch thu 2 tỷ tiền mặt trong 60 ngày",
      modelId: "gemini-4-hydrogen",
      clientTimestampMillis: nowMillis,
      createdAt: past,
    })
  );

  const validRecommendation = {
    response: {
      headline: "Kế hoạch giải phóng 2 tỷ VND trong 60 ngày",
      executiveSummary: "Ưu tiên thu hồi công nợ quá hạn và giải phóng hàng tồn kho chậm luân chuyển.",
      targetCashMillion: 2000,
      horizonLabel: "60 ngày",
      confidenceScore: 0.91,
      kpiHighlights: [{ label: "Mục tiêu", valueText: "2,000 triệu VND", tone: "POSITIVE" }],
      formulas: [{ name: "Tiền ròng", expression: "2,000M", result: "2,000 triệu VND" }],
      inventoryClearance: [],
      weeklySchedule: [{
        weekLabel: "Tuần 1-2",
        sourceEntity: "Saigon Co.op",
        sourceCategory: "AR",
        bookReleaseMillion: 2000,
        expectedCashMillion: 2000,
        cashCollectedMillion: 0,
        cumulativeExpectedMillion: 2000,
        cashShortfallMillion: 0,
        note: "Thu hồi công nợ quá hạn",
      }],
      assumptions: ["Thu 100% công nợ quá hạn"],
      dataSources: [{ sourceName: "Sổ cái AR", metricOrRecord: "INV-2026-01", confidencePct: 95 }],
      missingDataRequests: [],
      regulatoryNotes: ["Thông tư 99/2025/TT-BTC"],
    },
    totalBookReleaseMillion: 2000,
    totalSalesProceedsMillion: 2000,
    totalExpectedCashMillion: 2000,
    totalCashCollectedMillion: 0,
    totalClearancePnlMillion: 0,
    allocationGapMillion: 0,
    cashShortfallMillion: 0,
    allRulesPassed: true,
    checks: [{
      ruleId: "R1",
      passed: true,
      titleVi: "Phân bổ đủ mục tiêu",
      titleEn: "Target covered",
      detailVi: "Đạt 100%",
      detailEn: "100% covered",
    }],
    regulatoryMarketBrief: "Lãi suất cho vay SME dao động 7.5%-9.0%/năm.",
    groundedSources: [{ title: "Bộ Tài chính", uri: "https://mof.gov.vn" }],
    searchQueriesUsed: ["thông tư kế toán doanh nghiệp 2026"],
    modelId: "gemini-4-hydrogen",
  };

  const assistantMsgRef = aliceDb.collection("users").doc(ALICE_UID).collection("ai_cfo_messages").doc("msg_ai_001");
  await assertSucceeds(
    assistantMsgRef.set({
      userId: ALICE_UID,
      senderRole: "ASSISTANT",
      text: "Ưu tiên thu hồi công nợ quá hạn và giải phóng hàng tồn kho chậm luân chuyển.",
      modelId: "gemini-4-hydrogen",
      clientTimestampMillis: nowMillis + 1,
      recommendation: validRecommendation,
      createdAt: past,
    })
  );

  // List query succeeds for owner
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("ai_cfo_messages").get());

  // Update is forbidden (immutable chat turns)
  await assertFails(userMsgRef.update({ text: "Edited prompt" }));

  // Reject ghost field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("ai_cfo_messages").doc("msg_ghost").set({
      userId: ALICE_UID,
      senderRole: "USER",
      text: "Ghost field test",
      modelId: "gemini-4-hydrogen",
      clientTimestampMillis: nowMillis,
      isUser: true,
      createdAt: past,
    })
  );

  // Reject ASSISTANT message missing recommendation
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("ai_cfo_messages").doc("msg_missing_rec").set({
      userId: ALICE_UID,
      senderRole: "ASSISTANT",
      text: "Missing structured recommendation",
      modelId: "gemini-4-hydrogen",
      clientTimestampMillis: nowMillis,
      createdAt: past,
    })
  );

  // Cross-user and unauthenticated reads/deletes must fail
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("ai_cfo_messages").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("ai_cfo_messages").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("ai_cfo_messages").doc("msg_u_001").delete());

  // Owner can delete their own chat history messages
  await assertSucceeds(userMsgRef.delete());
  await assertSucceeds(assistantMsgRef.delete());
});



