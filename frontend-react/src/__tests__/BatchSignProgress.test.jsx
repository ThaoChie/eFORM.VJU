import { render, screen, fireEvent } from "@testing-library/react"
import { describe, it, expect, vi } from "vitest"
import BatchSignProgress from "../components/signature/BatchSignProgress"

describe("BatchSignProgress (UC-PIPE-01..03)", () => {
  it("renders real batch results and triggers retry only for failed items", () => {
    const onRetryFailed = vi.fn()
    const onClose = vi.fn()
    const results = [
      { scoreFormId: 101, studentName: "Nguyễn Văn A", studentCode: "23BCSE001", success: true },
      { scoreFormId: 102, studentName: "Trần Thị B", studentCode: "23BCSE002", success: false, errorReason: "ERR-030: Lỗi MinIO" },
    ]

    render(
      <BatchSignProgress
        count={2}
        results={results}
        processing={false}
        onRetryFailed={onRetryFailed}
        onClose={onClose}
      />
    )

    expect(screen.getByText(/Thành công 1, lỗi 1/i)).toBeInTheDocument()
    expect(screen.getByText(/Nguyễn Văn A/i)).toBeInTheDocument()
    expect(screen.getByText(/ERR-030: Lỗi MinIO/i)).toBeInTheDocument()

    fireEvent.click(screen.getByRole("button", { name: /Thử lại các phiếu lỗi/i }))
    expect(onRetryFailed).toHaveBeenCalledWith([102])

    fireEvent.click(screen.getByRole("button", { name: /Đóng/i }))
    expect(onClose).toHaveBeenCalled()
  })
})
