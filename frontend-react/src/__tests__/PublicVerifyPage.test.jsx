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

  it("shows uncertified status instead of ERR-048 for non-approved existing form", async () => {
    client.get.mockResolvedValueOnce({
      status: "SUBMITTED",
      studentCodeMasked: "23BC***01",
      isPadesCertified: false,
      hash: null,
    })

    render(
      <MemoryRouter initialEntries={["/verify/1025"]}>
        <Routes>
          <Route path="/verify/:id" element={<PublicVerifyPage />} />
        </Routes>
      </MemoryRouter>
    )

    expect(await screen.findByText(/Chưa được chứng nhận/i)).toBeInTheDocument()
    expect(screen.queryByText(/ERR-048/i)).not.toBeInTheDocument()
  })

  it("allows standalone PDF integrity check without entering form ID first", async () => {
    client.post.mockResolvedValueOnce({
      valid: true,
      uploadedHash: "b".repeat(64),
    })

    const { container } = render(
      <MemoryRouter initialEntries={["/verify"]}>
        <Routes>
          <Route path="/verify" element={<PublicVerifyPage />} />
        </Routes>
      </MemoryRouter>
    )

    const fileInput = container.querySelector('input[type="file"]')
    const pdfFile = new File(["%PDF-1.4 sample"], "signed.pdf", { type: "application/pdf" })
    fireEvent.change(fileInput, { target: { files: [pdfFile] } })
    fireEvent.click(screen.getByRole("button", { name: /Kiểm tra toàn vẹn/i }))

    await waitFor(() => {
      expect(client.post).toHaveBeenCalledWith(
        "/public/verify/check",
        expect.any(FormData),
        expect.any(Object)
      )
    })
    expect(await screen.findByText(/Văn bản nguyên bản, chữ ký số hợp lệ/i)).toBeInTheDocument()
  })
})
