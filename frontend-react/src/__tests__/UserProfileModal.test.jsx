import { render, screen, fireEvent, waitFor } from "@testing-library/react"
import { describe, it, expect, vi, beforeEach } from "vitest"
import UserProfileModal from "../components/profile/UserProfileModal"
import { client } from "../lib/axios/client"

vi.mock("../lib/axios/client", () => ({
  client: {
    post: vi.fn(),
  },
}))

vi.mock("../services/auth-service", () => ({
  authService: {
    updateNotificationPreferences: vi.fn(),
  },
}))

vi.mock("../stores/useAuthStore", () => ({
  useAuthStore: (selector) =>
    selector({
      user: {
        id: 1,
        fullName: "Nguyễn Văn A",
        email: "sv01@vju.ac.vn",
        userCode: "23BCSE001",
        role: "student",
        className: "BCSE2023",
        departmentName: "Khoa CNTT",
      },
    }),
}))

describe("UserProfileModal (UC-AUTH-05)", () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it("renders read-only notice and opens profile error ticket form", async () => {
    client.post.mockResolvedValueOnce({ message: "OK" })
    render(<UserProfileModal open={true} onClose={vi.fn()} />)

    expect(screen.getByText(/ở chế độ Chỉ đọc/i)).toBeInTheDocument()
    fireEvent.click(screen.getByRole("button", { name: /Báo sai sót thông tin/i }))

    fireEvent.change(screen.getByPlaceholderText(/Trường thông tin bị sai/i), {
      target: { value: "Họ và tên" },
    })
    fireEvent.change(screen.getByPlaceholderText(/Mô tả nội dung cần điều chỉnh/i), {
      target: { value: "Sai dấu tên" },
    })
    fireEvent.click(screen.getByRole("button", { name: /Gửi yêu cầu/i }))

    await waitFor(() => {
      expect(client.post).toHaveBeenCalledWith("/auth/profile-error-ticket", {
        fieldName: "Họ và tên",
        description: "Sai dấu tên",
      })
    })
  })
})
