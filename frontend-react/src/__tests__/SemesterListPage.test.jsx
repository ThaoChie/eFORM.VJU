import { render, screen, fireEvent, waitFor } from "@testing-library/react"
import { describe, it, expect, vi, beforeEach } from "vitest"
import SemesterListPage from "../pages/admin/semesters/SemesterListPage"
import { semesterService } from "../services/semester-service"

vi.mock("../services/semester-service", () => ({
  semesterService: {
    list: vi.fn(),
    create: vi.fn(),
    update: vi.fn(),
    delete: vi.fn(),
  },
}))

describe("SemesterListPage (UC-ADM-10)", () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it("loads semesters and filters by keyword", async () => {
    semesterService.list.mockResolvedValueOnce([
      { id: 1, semesterCode: "HK1_2026_2027", semesterName: "Học kỳ 1", academicYear: "2026-2027", isActive: true },
      { id: 2, semesterCode: "HK2_2025_2026", semesterName: "Học kỳ 2", academicYear: "2025-2026", isActive: false },
    ])

    render(<SemesterListPage />)
    expect(await screen.findByText("HK1_2026_2027")).toBeInTheDocument()
    expect(screen.getByText("HK2_2025_2026")).toBeInTheDocument()

    fireEvent.change(screen.getByPlaceholderText(/Tìm theo mã/i), { target: { value: "HK1" } })
    expect(screen.getByText("HK1_2026_2027")).toBeInTheDocument()
    expect(screen.queryByText("HK2_2025_2026")).not.toBeInTheDocument()
  })

  it("creates a new semester with uppercase code", async () => {
    semesterService.list.mockResolvedValue([])
    semesterService.create.mockResolvedValueOnce({ id: 3 })

    render(<SemesterListPage />)
    await screen.findByText(/Không có học kỳ phù hợp/i)

    fireEvent.click(screen.getByRole("button", { name: /Thêm mới học kỳ/i }))
    fireEvent.change(screen.getByPlaceholderText(/VD: HK1_2026_2027/i), { target: { value: "hk2_2026" } })
    fireEvent.change(screen.getByPlaceholderText(/VD: Học kỳ 1/i), { target: { value: "Học kỳ 2" } })
    const dateInputs = document.querySelectorAll('input[type="date"]')
    fireEvent.change(dateInputs[0], { target: { value: "2027-02-01" } })
    fireEvent.change(dateInputs[1], { target: { value: "2027-06-15" } })
    fireEvent.click(screen.getByRole("button", { name: /Lưu học kỳ/i }))

    await waitFor(() => {
      expect(semesterService.create).toHaveBeenCalledWith(
        expect.objectContaining({ semesterCode: "HK2_2026", semesterName: "Học kỳ 2" })
      )
    })
  })
})
