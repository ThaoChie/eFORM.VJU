import { AlertTriangle, CheckCircle2, FileCheck2, Search, ShieldCheck, Upload, XCircle } from "lucide-react"
import { useEffect, useState } from "react"
import { useNavigate, useParams } from "react-router-dom"
import toast from "react-hot-toast"
import { client } from "../../lib/axios/client"
import { Button, Card, Input } from "../../components/ui/Primitives"

export default function PublicVerifyPage() {
  const { id } = useParams()
  const navigate = useNavigate()

  const [lookupId, setLookupId] = useState(id || "")
  const [loading, setLoading] = useState(false)
  const [info, setInfo] = useState(null)
  const [notFound, setNotFound] = useState(false)

  const [selectedFile, setSelectedFile] = useState(null)
  const [checkingPdf, setCheckingPdf] = useState(false)
  const [checkResult, setCheckResult] = useState(null)

  const fetchVerifyInfo = async (targetId) => {
    if (!targetId || !String(targetId).trim()) return
    setLoading(true)
    setNotFound(false)
    setInfo(null)
    setCheckResult(null)
    try {
      const res = await client.get(`/public/verify/${String(targetId).trim()}`)
      setInfo(res)
    } catch {
      setNotFound(true)
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => {
    if (id) {
      setLookupId(id)
      fetchVerifyInfo(id)
    }
  }, [id])

  const handleLookupSubmit = (e) => {
    e.preventDefault()
    if (!lookupId.trim()) {
      toast.error("Vui lòng nhập mã phiếu cần tra cứu.")
      return
    }
    navigate(`/verify/${lookupId.trim()}`)
  }

  const handleFileChange = (e) => {
    const file = e.target.files?.[0]
    setCheckResult(null)
    if (!file) {
      setSelectedFile(null)
      return
    }
    const isPdf = file.type === "application/pdf" || file.name.toLowerCase().endsWith(".pdf")
    if (!isPdf) {
      toast.error("ERR-045: Vui lòng chọn file PDF.")
      setSelectedFile(null)
      return
    }
    setSelectedFile(file)
  }

  const handleCheckIntegrity = async () => {
    const targetId = id || lookupId.trim()
    if (!targetId) {
      toast.error("Vui lòng nhập mã phiếu trước khi kiểm tra file PDF.")
      return
    }
    if (!selectedFile) {
      toast.error("Vui lòng chọn file PDF cần kiểm tra.")
      return
    }
    setCheckingPdf(true)
    setCheckResult(null)
    try {
      const formData = new FormData()
      formData.append("file", selectedFile)
      const res = await client.post(`/public/verify/${targetId}/check`, formData, {
        headers: { "Content-Type": "multipart/form-data" },
      })
      setCheckResult(res)
    } catch (err) {
      toast.error(err.message || "Không thể đối chiếu toàn vẹn file PDF.")
    } finally {
      setCheckingPdf(false)
    }
  }

  return (
    <div className="min-h-screen bg-canvas py-8 px-4">
      <div className="mx-auto max-w-2xl space-y-5">
        <div className="text-center space-y-2">
          <img src="/logoVJU.png" alt="VJU Logo" className="mx-auto size-16 object-contain" />
          <h1 className="text-xl font-bold text-ink">
            Cổng Tra cứu &amp; Xác thực Phiếu ĐRL Công khai
          </h1>
          <p className="text-xs text-muted">
            Trường Đại học Việt Nhật – ĐHQGHN (UC-PUB-01 &amp; UC-PUB-02)
          </p>
        </div>

        <Card>
          <form onSubmit={handleLookupSubmit} className="flex gap-2">
            <Input
              value={lookupId}
              onChange={(e) => setLookupId(e.target.value)}
              placeholder="Nhập mã phiếu ĐRL (VD: 1024)..."
              className="flex-1"
            />
            <Button type="submit" variant="primary" loading={loading}>
              <Search className="size-4" />
              Tra cứu
            </Button>
          </form>
        </Card>

        {notFound && (
          <Card className="border-rose-200 bg-rose-50/70">
            <div className="flex items-center gap-3 text-rose-800 text-sm">
              <XCircle className="size-5 shrink-0 text-rose-600" />
              <span>ERR-048: Không tìm thấy phiếu tương ứng trên hệ thống.</span>
            </div>
          </Card>
        )}

        {info && (
          <Card>
            <div className="flex items-center gap-2.5 mb-4">
              {info.status === "DEAN_APPROVED" ? (
                <CheckCircle2 className="size-6 text-emerald-600 shrink-0" />
              ) : (
                <AlertTriangle className="size-6 text-amber-600 shrink-0" />
              )}
              <div>
                <h2 className="text-base font-semibold text-ink">
                  {info.status === "DEAN_APPROVED"
                    ? "Đã chứng nhận hợp lệ"
                    : "Chưa được chứng nhận"}
                </h2>
                <p className="text-xs text-muted">Thông tin chứng thực tối thiểu (không hiển thị điểm chi tiết)</p>
              </div>
            </div>

            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3 text-xs">
              <div className="rounded-lg bg-canvas p-3">
                <span className="text-muted block">Họ tên sinh viên</span>
                <span className="font-semibold text-ink">{info.studentName || "—"}</span>
              </div>
              <div className="rounded-lg bg-canvas p-3">
                <span className="text-muted block">Mã SV (ẩn một phần)</span>
                <span className="font-mono font-semibold text-ink">{info.studentCodeMasked || "—"}</span>
              </div>
              <div className="rounded-lg bg-canvas p-3">
                <span className="text-muted block">Lớp / Khoa</span>
                <span className="font-medium text-ink">
                  {[info.className, info.facultyName].filter(Boolean).join(" — ") || "—"}
                </span>
              </div>
              <div className="rounded-lg bg-canvas p-3">
                <span className="text-muted block">Học kỳ / Năm học</span>
                <span className="font-medium text-ink">
                  {[info.semesterName, info.academicYear].filter(Boolean).join(" — ") || "—"}
                </span>
              </div>
              <div className="rounded-lg bg-canvas p-3">
                <span className="text-muted block">Thời điểm chứng nhận</span>
                <span className="font-medium text-ink">
                  {info.approvedAt ? new Date(info.approvedAt).toLocaleString("vi-VN") : "—"}
                </span>
              </div>
              <div className="rounded-lg bg-canvas p-3">
                <span className="text-muted block">Đơn vị chứng thực</span>
                <span className="font-medium text-ink">{info.certificateIssuer || "Trường ĐH Việt Nhật"}</span>
              </div>
              <div className="rounded-lg bg-canvas p-3">
                <span className="text-muted block">Chế độ khóa</span>
                <span className="font-medium text-ink">
                  {info.isPadesCertified ? "DocMDP mức 1 (P=1)" : "Chưa khóa"}
                </span>
              </div>
              <div className="rounded-lg bg-canvas p-3 sm:col-span-2">
                <span className="text-muted block">Mã băm SHA-256 gốc</span>
                <span className="font-mono text-[11px] break-all text-ink">{info.hash || "—"}</span>
              </div>
              {Array.isArray(info.signers) && info.signers.length > 0 && (
                <div className="rounded-lg bg-canvas p-3 sm:col-span-2 space-y-1.5">
                  <span className="text-muted block font-medium">Các bên đã ký số xác nhận</span>
                  <div className="divide-y divide-line">
                    {info.signers.map((s, idx) => (
                      <div key={idx} className="flex flex-wrap items-center justify-between gap-2 py-1">
                        <div>
                          <span className="font-semibold text-ink">{s.signerName || "—"}</span>
                          <span className="ml-2 text-[11px] text-muted">({s.role || "SIGNER"})</span>
                        </div>
                        <span className="text-[11px] text-muted">
                          {s.signedAt ? new Date(s.signedAt).toLocaleString("vi-VN") : "—"}
                        </span>
                      </div>
                    ))}
                  </div>
                </div>
              )}
            </div>
          </Card>
        )}

        <Card>
          <div className="flex items-center gap-2 mb-3">
            <ShieldCheck className="size-5 text-brand" />
            <h2 className="text-sm font-semibold text-ink">
              Kiểm tra toàn vẹn file PDF (UC-PUB-02)
            </h2>
          </div>
          <p className="text-xs text-muted mb-3">
            Tải lên file PDF để đối chiếu mã băm SHA-256 với bản gốc đã lưu. File tải lên không được lưu giữ lại trên máy chủ.
          </p>
          <div className="flex flex-wrap items-center gap-3">
            <label className="flex items-center gap-2 rounded-lg border border-dashed border-slate-300 bg-canvas px-4 py-2.5 text-xs cursor-pointer hover:bg-slate-100">
              <Upload className="size-4 text-muted" />
              <span>{selectedFile ? selectedFile.name : "Chọn file PDF cần kiểm tra..."}</span>
              <input type="file" accept=".pdf,application/pdf" onChange={handleFileChange} className="hidden" />
            </label>
            <Button type="button" variant="primary" onClick={handleCheckIntegrity} loading={checkingPdf}>
              <FileCheck2 className="size-4" />
              Kiểm tra toàn vẹn
            </Button>
          </div>

          {checkResult && (
            <div
              className={`mt-4 rounded-lg border p-3 text-xs flex items-center gap-2.5 ${
                checkResult.valid
                  ? "border-emerald-200 bg-emerald-50 text-emerald-900"
                  : "border-rose-200 bg-rose-50 text-rose-900"
              }`}
            >
              {checkResult.valid ? (
                <CheckCircle2 className="size-5 text-emerald-600 shrink-0" />
              ) : (
                <XCircle className="size-5 text-rose-600 shrink-0" />
              )}
              <div>
                <p className="font-semibold">
                  {checkResult.valid
                    ? "Văn bản nguyên bản, chữ ký số hợp lệ"
                    : "Văn bản đã bị can thiệp chỉnh sửa hoặc không tồn tại trên hệ thống"}
                </p>
                {checkResult.uploadedHash && (
                  <p className="font-mono text-[11px] mt-1 break-all">
                    SHA-256 tính được: {checkResult.uploadedHash}
                  </p>
                )}
              </div>
            </div>
          )}
        </Card>
      </div>
    </div>
  )
}
