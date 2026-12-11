import { render, screen, fireEvent, waitFor } from "@testing-library/react"
import { MemoryRouter, Route, Routes } from "react-router-dom"
import { describe, it, expect, vi, beforeEach } from "vitest"
import PublicVerifyPage from "../pages/public/PublicVerifyPage"
import { client } from "../lib/axios/client"

vi.mock("../lib/axios/client", () => ({
  client: {
    get: vi.fn(),
    post: vi.fn(),
  },
}))

describe("PublicVerifyPage (UC-PUB-01 & UC-PUB-02)", () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it("displays verified certificate info for /verify/:id", async () => {
    client.get.mockResolvedValueOnce({
      status: "DEAN_APPROVED",
      studentCodeMasked: "23BC***01",
      approvedAt: "2026-11-20T10:00:00Z",
      certificateIssuer: "VJU",
      isPadesCertified: true,
      hash: "a".repeat(64),
    })

    render(
      <MemoryRouter initialEntries={["/verify/1024"]}>
        <Routes>
          <Route path="/verify/:id" element={<PublicVerifyPage />} />
        </Routes>
      </MemoryRouter>
    )

    expect(await screen.findByText(/Đã chứng nhận hợp lệ/i)).toBeInTheDocument()
    expect(screen.getByText("23BC***01")).toBeInTheDocument()
    expect(screen.getByText("a".repeat(64))).toBeInTheDocument()
  })

  it("shows ERR-048 when form is not found", async () => {
    client.get.mockRejectedValueOnce(new Error("404"))

    render(
      <MemoryRouter initialEntries={["/verify/99999"]}>
        <Routes>
          <Route path="/verify/:id" element={<PublicVerifyPage />} />
        </Routes>
      </MemoryRouter>
    )

    expect(await screen.findByText(/ERR-048/i)).toBeInTheDocument()
  })
})
