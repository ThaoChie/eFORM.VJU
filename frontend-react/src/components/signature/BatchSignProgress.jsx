import { AlertCircle, Check, Download, LoaderCircle, RotateCcw } from "lucide-react"
import { Button } from "../ui/Primitives"

export default function BatchSignProgress({
  count = 0,
  results = null,
  processing = false,
  retrying = false,
  onRetryFailed,
  onClose,
}) {
  const rows = Array.isArray(results) ? results : []
  const total = count || rows.length
  const successCount = rows.filter((r) => r.success).length
  const failedRows = rows.filter((r) => !r.success)
  const finished = !processing && rows.length > 0
  const progressPct = total > 0 ? Math.round(((processing ? 0 : rows.length) / total) * 100) : 0

  const handleExportCsv = () => {
    const header = ["STT", "MaPhieu", "SinhVien", "MaSV", "KetQua", "NguyenNhanLoi"]
    const lines = rows.map((r, idx) => [
      idx + 1,
      r.scoreFormId ?? "",
      r.studentName ?? "",
      r.studentCode ?? "",
      r.success ? "Thanh cong" : "Loi",
      r.errorReason ?? "",
    ])
    const csv =
      "\uFEFF" +
      [header, ...lines]
        .map((row) => row.map((c) => `"${String(c).replace(/"/g, '""')}"`).join(","))
        .join("\n")
    const blob = new Blob([csv], { type: "text/csv;charset=utf-8;" })
    const url = URL.createObjectURL(blob)
    const a = document.createElement("a")
    a.href = url
    a.download = "ket_qua_lo.csv"
    a.click()
    URL.revokeObjectURL(url)
  }

  return (
    <div>
      <div className="rounded-lg bg-canvas p-4">
        <div className="flex justify-between">
          <b>Tiến trình ký lô &amp; đóng gói PDF (DocMDP P=1)</b>
          <span>
            {processing ? `Đang xử lý ${total} phiếu...` : `${successCount + failedRows.length} / ${total}`}
          </span>
        </div>
        <div className="mt-3 h-2 overflow-hidden rounded-full bg-line">
          <div
            className="h-full bg-night transition-all"
            style={{ width: `${processing ? 45 : progressPct}%` }}
          />
        </div>
        <p className="mt-2 text-xs text-muted">
          {processing
            ? "Đang thực thi Pipeline 5 bước (Render, Chèn 3 chữ ký, Chứng nhận DocMDP, Băm SHA-256, Lưu MinIO)..."
            : `Thành công ${successCount}, lỗi ${failedRows.length}`}
        </p>
      </div>

      <div className="mt-4 max-h-72 overflow-auto rounded-lg border border-line">
        {processing ? (
          <div className="flex items-center justify-center gap-2 p-8 text-sm text-muted">
            <LoaderCircle className="size-5 animate-spin text-brand" />
            <span>Đang xử lý giao dịch độc lập cho từng phiếu...</span>
          </div>
        ) : rows.length === 0 ? (
          <div className="p-6 text-center text-xs text-muted">Chưa có kết quả xử lý.</div>
        ) : (
          rows.map((row, i) => (
            <div
              key={row.scoreFormId ?? i}
              className="flex items-center gap-3 border-b border-line p-3 last:border-0 text-sm"
            >
              <span className="w-6 text-xs text-muted">{i + 1}</span>
              <span className="flex-1 truncate">
                {row.studentName || `Phiếu #${row.scoreFormId}`}
                {row.studentCode ? ` (${row.studentCode})` : ""}
              </span>
              {!row.success ? (
                <span className="inline-flex items-center gap-1 text-xs text-brand">
                  <AlertCircle className="size-4 shrink-0" />
                  {row.errorReason || "Lỗi xử lý pipeline"}
                </span>
              ) : (
                <span className="inline-flex items-center gap-1 text-xs text-emerald-700 font-medium">
                  <Check className="size-4 shrink-0" />
                  Hoàn tất
                </span>
              )}
            </div>
          ))
        )}
      </div>

      {finished && (
        <div className="mt-4 flex flex-wrap justify-end gap-2">
          <Button type="button" variant="secondary" onClick={handleExportCsv}>
            <Download className="size-4" />
            Tải báo cáo CSV
          </Button>
          {failedRows.length > 0 && onRetryFailed && (
            <Button
              type="button"
              variant="danger"
              loading={retrying}
              onClick={() => onRetryFailed(failedRows.map((r) => r.scoreFormId))}
            >
              <RotateCcw className="size-4" />
              Thử lại các phiếu lỗi ({failedRows.length})
            </Button>
          )}
          <Button type="button" variant="primary" onClick={onClose}>
            Đóng
          </Button>
        </div>
      )}
    </div>
  )
}
