import { render, screen, fireEvent, waitFor } from "@testing-library/react"
import { MemoryRouter } from "react-router-dom"
import { describe, it, expect, vi, beforeEach } from "vitest"
import ChangePasswordModal from "../components/auth/ChangePasswordModal"
import { authService } from "../services/auth-service"

vi.mock("../services/auth-service", () => ({
  authService: {
    changePassword: vi.fn(),
  },
}))

vi.mock("../stores/useAuthStore", () => ({
  useAuthStore: (selector) => selector({ logout: vi.fn() }),
}))

describe("ChangePasswordModal (UC-AUTH-02 / BR-09)", () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it("hides Cancel button when forced=true on first login", () => {
    render(
      <MemoryRouter>
        <ChangePasswordModal open={true} forced={true} onClose={vi.fn()} />
      </MemoryRouter>
    )
    expect(screen.queryByText("Hủy")).not.toBeInTheDocument()
    expect(screen.getByText(/Đăng nhập lần đầu/i)).toBeInTheDocument()
  })

  it("shows Cancel button when forced=false", () => {
    render(
      <MemoryRouter>
        <ChangePasswordModal open={true} forced={false} onClose={vi.fn()} />
      </MemoryRouter>
    )
    expect(screen.getByText("Hủy")).toBeInTheDocument()
  })

  it("validates password policy (min 8 chars, upper, lower, digit) and mismatch", async () => {
    render(
      <MemoryRouter>
        <ChangePasswordModal open={true} forced={false} onClose={vi.fn()} />
      </MemoryRouter>
    )
    fireEvent.change(screen.getByPlaceholderText("Nhập mật khẩu hiện tại"), {
      target: { value: "OldPass1" },
    })
    fireEvent.change(screen.getByPlaceholderText("Tối thiểu 8 ký tự (hoa, thường, số)"), {
      target: { value: "weak" },
    })
    fireEvent.change(screen.getByPlaceholderText("Nhập lại mật khẩu mới"), {
      target: { value: "different" },
    })
    fireEvent.click(screen.getByRole("button", { name: /Lưu thay đổi/i }))

    expect(await screen.findByText(/tối thiểu 8 ký tự/i)).toBeInTheDocument()
    expect(screen.getByText(/Mật khẩu nhập lại không khớp/i)).toBeInTheDocument()
    expect(authService.changePassword).not.toHaveBeenCalled()
  })

  it("submits valid password change", async () => {
    authService.changePassword.mockResolvedValueOnce({ success: true })
    render(
      <MemoryRouter>
        <ChangePasswordModal open={true} forced={false} onClose={vi.fn()} />
      </MemoryRouter>
    )
    fireEvent.change(screen.getByPlaceholderText("Nhập mật khẩu hiện tại"), {
      target: { value: "OldPass1" },
    })
    fireEvent.change(screen.getByPlaceholderText("Tối thiểu 8 ký tự (hoa, thường, số)"), {
      target: { value: "Vju@2026a" },
    })
    fireEvent.change(screen.getByPlaceholderText("Nhập lại mật khẩu mới"), {
      target: { value: "Vju@2026a" },
    })
    fireEvent.click(screen.getByRole("button", { name: /Lưu thay đổi/i }))

    await waitFor(() => {
      expect(authService.changePassword).toHaveBeenCalledWith("OldPass1", "Vju@2026a")
    })
  })
})
