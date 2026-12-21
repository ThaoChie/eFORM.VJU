import { render } from "@testing-library/react"
import { MemoryRouter, Route, Routes } from "react-router-dom"
import { describe, it, expect, vi, beforeEach } from "vitest"
import { client } from "../lib/axios/client"
import { useAuthStore } from "../stores/useAuthStore"

import AdminDashboard from "../pages/admin/AdminDashboard"
import EvaluationPeriodListPage from "../pages/admin/evaluation-periods/EvaluationPeriodListPage"
import FormVersionListPage from "../pages/admin/form-versions/FormVersionListPage"
import FormVersionCreatePage from "../pages/admin/form-versions/FormVersionCreatePage"
import FieldCodeListPage from "../pages/admin/field-codes/FieldCodeListPage"
import FieldCodeCreatePage from "../pages/admin/field-codes/FieldCodeCreatePage"
import DirectoryPage from "../pages/admin/directory/DirectoryPage"
import ApprovalQueuePage from "../pages/admin/approvals/ApprovalQueuePage"
import SchoolReportPage from "../pages/admin/reports/SchoolReportPage"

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

describe("Admin Screens Smoke & Rendering Unit Tests", () => {
  beforeEach(() => {
    vi.clearAllMocks()
    client.get.mockResolvedValue([])
    client.post.mockResolvedValue({})
    client.put.mockResolvedValue({})
    client.delete.mockResolvedValue({})
    useAuthStore.setState({
      user: {
        id: 1,
        fullName: "Quản trị viên",
        email: "admin@drl.edu.vn",
        role: "admin",
      },
      token: "admin-token",
    })
  })

  it("renders AdminDashboard without crashing", () => {
    client.get.mockResolvedValueOnce({
      totalUsers: 120,
      totalClasses: 10,
      totalDepartments: 4,
      pendingApprovals: 3,
      recentActivities: [],
    })
    const { container } = render(
      <MemoryRouter>
        <AdminDashboard />
      </MemoryRouter>
    )
    expect(container).toBeTruthy()
  })

  it("renders EvaluationPeriodListPage without crashing", () => {
    const { container } = render(
      <MemoryRouter>
        <EvaluationPeriodListPage />
      </MemoryRouter>
    )
    expect(container).toBeTruthy()
  })

  it("renders FormVersionListPage without crashing", () => {
    const { container } = render(
      <MemoryRouter>
        <FormVersionListPage />
      </MemoryRouter>
    )
    expect(container).toBeTruthy()
  })

  it("renders FormVersionCreatePage without crashing", () => {
    const { container } = render(
      <MemoryRouter>
        <FormVersionCreatePage />
      </MemoryRouter>
    )
    expect(container).toBeTruthy()
  })

  it("renders FieldCodeListPage without crashing", () => {
    const { container } = render(
      <MemoryRouter>
        <FieldCodeListPage />
      </MemoryRouter>
    )
    expect(container).toBeTruthy()
  })

  it("renders FieldCodeCreatePage without crashing", () => {
    const { container } = render(
      <MemoryRouter>
        <FieldCodeCreatePage />
      </MemoryRouter>
    )
    expect(container).toBeTruthy()
  })

  it("renders DirectoryPage without crashing", () => {
    const { container } = render(
      <MemoryRouter initialEntries={["/admin/directory/users"]}>
        <Routes>
          <Route path="/admin/directory/:tab" element={<DirectoryPage />} />
        </Routes>
      </MemoryRouter>
    )
    expect(container).toBeTruthy()
  })

  it("renders ApprovalQueuePage without crashing", () => {
    const { container } = render(
      <MemoryRouter>
        <ApprovalQueuePage />
      </MemoryRouter>
    )
    expect(container).toBeTruthy()
  })

  it("renders SchoolReportPage without crashing", () => {
    const { container } = render(
      <MemoryRouter>
        <SchoolReportPage />
      </MemoryRouter>
    )
    expect(container).toBeTruthy()
  })
})
