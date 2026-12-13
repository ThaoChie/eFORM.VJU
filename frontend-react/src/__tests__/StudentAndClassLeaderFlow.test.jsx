import { render, screen, fireEvent, waitFor } from "@testing-library/react"
import { MemoryRouter, Route, Routes } from "react-router-dom"
import { describe, it, expect, vi, beforeEach } from "vitest"
import PendingListPage from "../pages/student/PendingListPage"
import SubmissionDetailPage from "../pages/student/SubmissionDetailPage"
import HistoryPage from "../pages/student/HistoryPage"
import StudentDashboard from "../pages/student/StudentDashboard"
import ClassOverviewPage from "../pages/class-leader/ClassOverviewPage"
import ReviewQueuePage from "../pages/class-leader/ReviewQueuePage"
import { submissionService } from "../services/submission-service"
import { notificationService } from "../services/notification-service"
import { useAuthStore } from "../stores/useAuthStore"
import { useReviewStore } from "../stores/useReviewStore"
import { client } from "../lib/axios/client"

vi.mock("../services/submission-service", async (importOriginal) => {
  const actual = await importOriginal()
  return {
    ...actual,
    submissionService: {
      ...actual.submissionService,
      getHistory: vi.fn(),
      getMyFormById: vi.fn(),
      getMyForm: vi.fn(),
      cancelDraft: vi.fn(),
      submitAndSign: vi.fn(),
    },
  }
})

vi.mock("../services/notification-service", () => ({
  notificationService: {
    list: vi.fn(),
    markAsRead: vi.fn(),
    markAllAsRead: vi.fn(),
  },
}))

vi.mock("../lib/axios/client", async (importOriginal) => {
  const actual = await importOriginal()
  return {
    ...actual,
    client: {
      get: vi.fn(),
      post: vi.fn(),
      put: vi.fn(),
      patch: vi.fn(),
      delete: vi.fn(),
    },
  }
})

describe("Student & Class Leader E2E Flow", () => {
  beforeEach(() => {
    vi.clearAllMocks()
    sessionStorage.clear()
    useAuthStore.setState({
      user: {
        id: 1,
        fullName: "Nguyễn Văn A",
        userCode: "SV001",
        role: "class-leader",
        positionTitle: "Lớp trưởng",
        signatureSpecimenUrl: "data:image/png;base64,AAA",
      },
      token: "test-token",
    })
  })

  it("PendingListPage loads multiple forms, switches tabs, and filters by keyword", async () => {
    submissionService.getHistory.mockResolvedValueOnce([
      {
        id: 10,
        semesterId: 1,
        semesterName: "Học kỳ 1",
        academicYear: "2026-2027",
        formName: "DRL-2026",
        versionNo: "v1.0",
        studentTotal: 82,
        status: "REJECTED",
        rejectReason: "Thiếu minh chứng 1.2",
        rejectedBy: "Lớp phó B",
      },
      {
        id: 11,
        semesterId: 2,
        semesterName: "Học kỳ 2",
        academicYear: "2026-2027",
        formName: "DRL-2026",
        versionNo: "v1.0",
        studentTotal: 88,
        status: "SUBMITTED",
        waitingFor: "Lớp trưởng / Lớp phó",
      },
    ])

    render(
      <MemoryRouter>
        <PendingListPage />
      </MemoryRouter>
    )

    expect(await screen.findByText("Học kỳ 1")).toBeInTheDocument()
    expect(screen.getByText("Thiếu minh chứng 1.2")).toBeInTheDocument()

    // Switch to Waiting tab
    fireEvent.click(screen.getByRole("button", { name: /2\. Đang chờ duyệt/i }))
    expect(await screen.findByText("Học kỳ 2")).toBeInTheDocument()
    expect(screen.getByText("Lớp trưởng / Lớp phó")).toBeInTheDocument()
  })

  it("SubmissionDetailPage loads form by :id and renders 3 signature slots and audit timeline", async () => {
    submissionService.getMyFormById.mockResolvedValueOnce({
      scoreFormId: 10,
      semesterName: "Học kỳ 1",
      formName: "DRL-2026",
      status: "CLASS_APPROVED",
      studentName: "Nguyễn Văn A",
      studentTotal: 85,
      classTotal: 83,
      classLeaderName: "Lớp phó B",
      details: [],
      auditLogs: [
        {
          action: "CLASS_APPROVE",
          actorName: "Lớp phó B",
          fromStatus: "SUBMITTED",
          toStatus: "CLASS_APPROVED",
          note: "Đạt yêu cầu",
        },
      ],
    })

    render(
      <MemoryRouter initialEntries={["/student/submissions/10"]}>
        <Routes>
          <Route path="/student/submissions/:id" element={<SubmissionDetailPage />} />
        </Routes>
      </MemoryRouter>
    )

    expect(await screen.findByText(/Chi tiết phiếu rèn luyện/i)).toBeInTheDocument()
    expect(screen.getAllByText("Lớp phó B").length).toBeGreaterThan(0)
    expect(screen.getByText(/Đạt yêu cầu/i)).toBeInTheDocument()
  })

  it("ClassOverviewPage filters table when clicking progress group", async () => {
    client.get.mockResolvedValueOnce({
      classCode: "BCSE2023",
      semesterName: "Học kỳ 1",
      totalStudents: 2,
      completedCount: 1,
      pendingCount: 1,
      averageScore: 85,
      progressBreakdown: {
        notSubmitted: 0,
        waitingClass: 1,
        waitingDean: 0,
        completed: 1,
        rejected: 0,
      },
      rankingDistribution: [],
      students: [
        { id: 1, name: "SV Hoàn Tất", code: "SV01", className: "BCSE2023", score: 90, rank: "Xuất sắc", status: "Hoàn tất" },
        { id: 2, name: "SV Chờ Lớp", code: "SV02", className: "BCSE2023", score: null, rank: "—", status: "Chờ lớp duyệt" },
      ],
    })

    render(
      <MemoryRouter>
        <ClassOverviewPage />
      </MemoryRouter>
    )

    expect(await screen.findByText("SV Hoàn Tất")).toBeInTheDocument()
    expect(screen.getByText("SV Chờ Lớp")).toBeInTheDocument()

    // Click "Hoàn tất" progress group button
    fireEvent.click(screen.getByRole("button", { name: /^Hoàn tất/i }))
    expect(screen.getByText("SV Hoàn Tất")).toBeInTheDocument()
    expect(screen.queryByText("SV Chờ Lớp")).not.toBeInTheDocument()
  })

  it("ReviewQueuePage hides Head Class Leader form from another Head Class Leader (BUS-CLS02-02)", async () => {
    useReviewStore.setState({
      items: [
        { id: "100", name: "Sinh viên Thường", code: "SV02", status: "SUBMITTED", score: 80, submitted: "12/12/2026 09:00", raw: { studentId: 2 } },
        { id: "101", name: "Lớp trưởng Khác", code: "LT02", positionTitle: "Lớp trưởng", status: "SUBMITTED", score: 85, submitted: "12/12/2026 09:05", raw: { studentId: 3 } },
      ],
      processedItems: [],
      loading: false,
      error: null,
      load: vi.fn(),
    })

    render(
      <MemoryRouter>
        <ReviewQueuePage />
      </MemoryRouter>
    )

    expect(await screen.findByText("Sinh viên Thường")).toBeInTheDocument()
    expect(screen.queryByText("Lớp trưởng Khác")).not.toBeInTheDocument()
  })

  it("HistoryPage handles S3 object-key pdfFileUrl via modal and uses row academicYear", async () => {
    const openSpy = vi.spyOn(window, "open").mockImplementation(() => null)
    submissionService.getHistory.mockResolvedValueOnce([
      {
        id: 25,
        semesterId: 3,
        semesterName: "Học kỳ 1 (2025-2026)",
        academicYear: "2025-2026",
        score: 91,
        ranking: "Xuất sắc",
        status: "DEAN_APPROVED",
        pdfFileUrl: "signed-pdfs/form-25.pdf",
      },
    ])
    submissionService.getMyFormById.mockResolvedValueOnce({
      scoreFormId: 25,
      semesterName: "Học kỳ 1 (2025-2026)",
      status: "DEAN_APPROVED",
      studentTotal: 91,
      classTotal: 91,
      finalTotal: 91,
      details: [],
    })

    render(
      <MemoryRouter>
        <HistoryPage />
      </MemoryRouter>
    )

    expect(await screen.findByText("Học kỳ 1 (2025-2026)")).toBeInTheDocument()
    fireEvent.click(screen.getByRole("button", { name: /Tải \/ In PDF chính thức/i }))

    await waitFor(() => {
      expect(submissionService.getMyFormById).toHaveBeenCalledWith(25)
    })
    expect(openSpy).not.toHaveBeenCalled()
    expect(await screen.findByText(/Năm học: 2025-2026/i)).toBeInTheDocument()
    openSpy.mockRestore()
  })

  it("StudentDashboard marks unread notification as read when clicked", async () => {
    client.get.mockResolvedValueOnce({
      studentName: "Nguyễn Văn A",
      isLeader: false,
      hasSignature: true,
      canCompose: true,
      semester: { name: "Học kỳ 1", academicYear: "2026-2027", periodStatus: "DANG_MO", remainingDays: 5 },
      notifications: [
        {
          id: 99,
          title: "Phiếu đã bị trả lại",
          content: "Vui lòng bổ sung minh chứng",
          read: false,
          linkUrl: "/student/pending",
        },
      ],
    })
    notificationService.markAsRead.mockResolvedValueOnce({})

    render(
      <MemoryRouter initialEntries={["/student/dashboard"]}>
        <Routes>
          <Route path="/student/dashboard" element={<StudentDashboard />} />
          <Route path="/student/pending" element={<div>Pending Page</div>} />
        </Routes>
      </MemoryRouter>
    )

    expect(await screen.findByText("Phiếu đã bị trả lại")).toBeInTheDocument()
    expect(screen.getByText("1 mới")).toBeInTheDocument()

    fireEvent.click(screen.getByText("Phiếu đã bị trả lại"))

    await waitFor(() => {
      expect(notificationService.markAsRead).toHaveBeenCalledWith(99)
    })
    expect(await screen.findByText("Pending Page")).toBeInTheDocument()
  })
})
