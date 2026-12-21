import { render, screen, fireEvent, waitFor } from "@testing-library/react"
import { MemoryRouter } from "react-router-dom"
import { describe, it, expect, vi, beforeEach } from "vitest"
import LoginPage from "../pages/login/LoginPage"
import { useAuthStore } from "../stores/useAuthStore"

describe("LoginPage (UC-AUTH-01)", () => {
  beforeEach(() => {
    vi.clearAllMocks()
    useAuthStore.setState({
      user: null,
      token: null,
      loading: false,
      login: vi.fn(),
    })
  })

  it("shows ERR-001 when submitting empty email and password", async () => {
    render(
      <MemoryRouter initialEntries={["/login"]}>
        <LoginPage />
      </MemoryRouter>
    )

    fireEvent.click(screen.getByRole("button", { name: /Đăng nhập/i }))
    expect(await screen.findByText(/ERR-001/i)).toBeInTheDocument()
  })

  it("shows ERR-005 when redirected with expired=1", async () => {
    render(
      <MemoryRouter initialEntries={["/login?expired=1"]}>
        <LoginPage />
      </MemoryRouter>
    )

    expect(await screen.findByText(/ERR-005/i)).toBeInTheDocument()
  })

  it("shows ERR-004 and Retry button on network error", async () => {
    const loginMock = vi.fn().mockRejectedValueOnce(Object.assign(new Error("Network Error"), { isNetworkError: true }))
    useAuthStore.setState({ login: loginMock })

    render(
      <MemoryRouter initialEntries={["/login"]}>
        <LoginPage />
      </MemoryRouter>
    )

    fireEvent.change(screen.getByPlaceholderText("admin@drl.edu.vn"), { target: { value: "sv@vju.ac.vn" } })
    fireEvent.change(screen.getByPlaceholderText("Nhập mật khẩu"), { target: { value: "Abcd1234" } })
    fireEvent.click(screen.getByRole("button", { name: /Đăng nhập/i }))

    expect(await screen.findByText(/ERR-004/i)).toBeInTheDocument()
    expect(screen.getByRole("button", { name: /Thử lại/i })).toBeInTheDocument()
  })

  it("disables login button while loading", () => {
    useAuthStore.setState({ loading: true })

    render(
      <MemoryRouter initialEntries={["/login"]}>
        <LoginPage />
      </MemoryRouter>
    )

    expect(screen.getByRole("button", { name: /Đăng nhập/i })).toBeDisabled()
  })
})
