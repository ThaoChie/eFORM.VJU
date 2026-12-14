import { ArrowLeft, CheckSquare, FileText, CheckCircle2, RotateCcw, AlertTriangle, Layers, Clock, Search, Paperclip, MessageSquare, ClipboardList, Eye } from "lucide-react"
import { useState, useEffect, useMemo } from "react"
import { useNavigate, useParams } from "react-router-dom"
import { toast } from "react-hot-toast"
import { useAuthStore } from "../../stores/useAuthStore"
import { reviewService } from "../../services/review-service"
import { client, getProofUrl } from "../../lib/axios/client"
import BatchSignProgress from "../../components/signature/BatchSignProgress"
import SignConfirmModal from "../../components/signature/SignConfirmModal"
import PdfViewer from "../../components/ui/PdfViewer"
import EvidenceViewer from "../../components/ui/EvidenceViewer"
import { Button, Card, Modal, Textarea } from "../../components/ui/Primitives"

const getRankLabel = (score) => {
  const val = Number(score ?? 0)
  if (val >= 90) return "Xuất sắc"
  if (val >= 80) return "Tốt"
  if (val >= 65) return "Khá"
  if (val >= 50) return "Trung bình"
  if (val >= 35) return "Yếu"
  return "Kém"
}

const parseProofItems = (proofUrl) => {
  if (!proofUrl) return []
  const raw = String(proofUrl).trim()
  if (!raw) return []
  if (raw.startsWith("[")) {
    try {
      const arr = JSON.parse(raw)
      if (Array.isArray(arr)) {
        return arr
          .map((item, idx) => {
            const url = typeof item === "string" ? item : item?.url
            if (!url) return null
            return {
              url: getProofUrl(url),
              name: item?.name || url.split("/").pop() || `Minh chứng ${idx + 1}`,
            }
          })
          .filter(Boolean)
      }
    } catch {}
  }
  return raw
    .split(",")
    .map((u, idx) => {
      const clean = u.trim()
      if (!clean) return null
      return {
        url: getProofUrl(clean),
        name: clean.split("/").pop() || `Minh chứng ${idx + 1}`,
      }
    })
    .filter(Boolean)
}

export default function BatchDetailPage() {
  const navigate = useNavigate()
  const { classId } = useParams()
  const user = useAuthStore((s) => s.user)

  const [forms, setForms] = useState([])
  const [loading, setLoading] = useState(false)
  const [tab, setTab] = useState("ALL") // "ALL" | "PENDING" | "APPROVED"
  const [searchQuery, setSearchQuery] = useState("")
  const [onlyDiff, setOnlyDiff] = useState(false)
  const [onlyLowRank, setOnlyLowRank] = useState(false)
  const [rightTab, setRightTab] = useState("PREVIEW") // "SCORES" | "PROOFS" | "COMMENTS" | "PREVIEW"
  const [previewProof, setPreviewProof] = useState(null)
  const [selected, setSelected] = useState([]) // Array of form IDs to sign/reject
  const [selectedFormId, setSelectedFormId] = useState(null)
  const [activeDetail, setActiveDetail] = useState(null)
  const [loadingDetail, setLoadingDetail] = useState(false)
  const [classNameInfo, setClassNameInfo] = useState("")
  const [classCodeInfo, setClassCodeInfo] = useState("")
  const [sign, setSign] = useState(false)
  const [progress, setProgress] = useState(false)
  const [submitting, setSubmitting] = useState(false)
  const [batchResults, setBatchResults] = useState([])
  const [retrying, setRetrying] = useState(false)

  // Modal trả lại phiếu (Reject - hỗ trợ đơn lẻ và hàng loạt)
  const [rejectModalOpen, setRejectModalOpen] = useState(false)
  const [rejectTargetIds, setRejectTargetIds] = useState([])
  const [rejectReason, setRejectReason] = useState("")

  // Dean signature specimen
  const deanSig = useMemo(() => {
    if (!user) return null
    return (
      (user?.id ? localStorage.getItem(`user_signature_${user.id}`) : null) ||
      user.signatureSpecimenUrl ||
      null
    )
  }, [user])

  // Phân loại danh sách phiếu
  const pendingForms = useMemo(
    () => forms.filter((f) => f.status === "CLASS_APPROVED"),
    [forms]
  )
  const approvedForms = useMemo(
    () => forms.filter((f) => f.status === "DEAN_APPROVED"),
    [forms]
  )

  const displayForms = useMemo(() => {
    let base = forms
    if (tab === "PENDING") base = pendingForms
    else if (tab === "APPROVED") base = approvedForms

    if (searchQuery.trim()) {
      const kw = searchQuery.trim().toLowerCase()
      base = base.filter(
        (f) =>
          (f.name || "").toLowerCase().includes(kw) ||
          (f.code || f.studentCode || "").toLowerCase().includes(kw)
      )
    }

    if (onlyDiff) {
      base = base.filter((f) => {
        const sv = f.score != null ? Number(f.score) : null
        const cl = f.classScore != null ? Number(f.classScore) : null
        return sv != null && cl != null && sv !== cl
      })
    }

    if (onlyLowRank) {
      base = base.filter((f) => {
        const effective = f.classScore != null ? Number(f.classScore) : Number(f.score ?? 0)
        return effective < 50
      })
    }

    return base
  }, [tab, forms, pendingForms, approvedForms, searchQuery, onlyDiff, onlyLowRank])

  // Load forms for this class or department
  const fetchForms = async (forceApprovedTab = false) => {
    setLoading(true)
    try {
      let list = []
      try {
        list = await reviewService.getBatchForms(classId || "all", "ALL")
      } catch {
        list = await reviewService.list(0, 200)
      }

      if (!Array.isArray(list)) list = []

      // Lọc theo classId nếu không phải 'all'
      let filtered = list
      if (classId && classId !== "all") {
        const matches = list.filter((f) => {
          const rawClassId = f.raw?.student?.classEntity?.id
          const rawClassCode = f.raw?.student?.classEntity?.classCode
          return (
            String(rawClassId) === String(classId) ||
            String(rawClassCode).toLowerCase() === String(classId).toLowerCase() ||
            String(f.className).toLowerCase() === String(classId).toLowerCase()
          )
        })
        if (matches.length > 0) {
          filtered = matches
        }
      }

      setForms(filtered)

      const pCount = filtered.filter((f) => f.status === "CLASS_APPROVED").length
      const aCount = filtered.filter((f) => f.status === "DEAN_APPROVED").length

      // Tự động chuyển tab thông minh
      if (forceApprovedTab || (pCount === 0 && aCount > 0)) {
        setTab("APPROVED")
      } else if (pCount > 0 && aCount === 0) {
        setTab("PENDING")
      }

      // Mặc định chọn tất cả phiếu chờ duyệt
      const pendingIds = filtered
        .filter((f) => f.status === "CLASS_APPROVED")
        .map((f) => String(f.id))
      setSelected(pendingIds)

      if (filtered.length > 0) {
        setClassNameInfo(filtered[0]?.className || "")
        setClassCodeInfo(filtered[0]?.raw?.student?.classEntity?.classCode || "")
        // Đặt phiếu xem trước ban đầu
        setSelectedFormId((prev) => {
          if (prev && filtered.some((f) => String(f.id) === String(prev))) {
            return prev
          }
          return (
            filtered.find((f) => f.status === "CLASS_APPROVED")?.id ||
            filtered[0]?.id ||
            null
          )
        })
      } else if (classId && classId !== "all") {
        try {
          const cls = await client.get(`/classes/${classId}`)
          if (cls?.className) setClassNameInfo(cls.className)
          if (cls?.classCode) setClassCodeInfo(cls.classCode)
        } catch {}
      }
    } catch (err) {
      console.error("Lỗi khi tải danh sách phiếu lô:", err)
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => {
    fetchForms()
  }, [classId])

  // Form đang được chọn để xem chi tiết
  const currentForm = useMemo(() => {
    if (!selectedFormId) return displayForms[0] || forms[0] || null
    return (
      forms.find((f) => String(f.id) === String(selectedFormId)) ||
      displayForms[0] ||
      forms[0] ||
      null
    )
  }, [selectedFormId, forms, displayForms])

  // Tải chi tiết phiếu hiện tại để xem trước bản PDF
  useEffect(() => {
    let isMounted = true
    if (!currentForm?.id) {
      setActiveDetail(null)
      return
    }

    const fetchDetail = async () => {
      setLoadingDetail(true)
      try {
        const res = await reviewService.getDetail(currentForm.id)
        if (isMounted) setActiveDetail(res)
      } catch (err) {
        console.error("Lỗi khi tải chi tiết phiếu:", err)
      } finally {
        if (isMounted) setLoadingDetail(false)
      }
    }

    fetchDetail()
    return () => {
      isMounted = false
    }
  }, [currentForm?.id])

  const handleOpenSignModal = () => {
    if (selected.length === 0) {
      toast.error("Vui lòng chọn ít nhất 1 phiếu chờ duyệt để ký.")
      return
    }
    if (selected.length > 50) {
      toast.error("ERR-051: Lô vượt quá 50 phiếu. Vui lòng chia nhỏ lô.")
      return
    }

    if (!deanSig) {
      toast.error("Bạn chưa có chữ ký số. Vui lòng tải lên chữ ký trước khi duyệt.")
      navigate("/dean/signature")
      return
    }

    setSign(true)
  }

  const mapBatchResults = (res, ids) => {
    const formMap = new Map(forms.map((f) => [String(f.id), f]))
    const apiResults = Array.isArray(res?.results) ? res.results : []
    if (apiResults.length === 0) {
      return ids.map((id) => {
        const f = formMap.get(String(id))
        return {
          scoreFormId: id,
          studentName: f?.name || `Phiếu #${id}`,
          studentCode: f?.studentCode || "",
          success: true,
          errorReason: null,
        }
      })
    }
    return apiResults.map((r) => {
      const f = formMap.get(String(r.scoreFormId))
      return {
        ...r,
        studentName: f?.name || `Phiếu #${r.scoreFormId}`,
        studentCode: f?.studentCode || "",
      }
    })
  }

  const handleConfirmBatchSign = async () => {
    setSign(false)
    setSubmitting(true)
    setBatchResults([])
    setProgress(true)
    const selectedIds = selected.filter(Boolean)

    try {
      const res = selectedIds.length > 0
        ? await client.post("/workflow/dean/approve-batch", {
            ids: selectedIds.map(Number),
            signatureBase64: deanSig,
          })
        : { results: [] }
      const mapped = mapBatchResults(res, selectedIds)
      setBatchResults(mapped)
      const okCount = mapped.filter((r) => r.success).length
      const failCount = mapped.length - okCount
      if (failCount === 0) {
        toast.success(`Đã ký và phê duyệt thành công ${okCount} phiếu!`)
      } else {
        toast.error(`Hoàn tất ${okCount} phiếu, lỗi ${failCount} phiếu. Bạn có thể bấm Thử lại.`)
      }
    } catch (err) {
      toast.error(err.message || "Lỗi khi ký duyệt lô")
      setProgress(false)
    } finally {
      setSubmitting(false)
    }
  }

  const handleRetryFailed = async (failedIds) => {
    if (!failedIds || failedIds.length === 0) return
    setRetrying(true)
    try {
      const res = await client.post("/workflow/dean/retry-batch", {
        ids: failedIds.map(Number),
        signatureBase64: deanSig,
      })
      const retriedMap = new Map(mapBatchResults(res, failedIds).map((r) => [String(r.scoreFormId), r]))
      setBatchResults((prev) =>
        prev.map((item) => retriedMap.get(String(item.scoreFormId)) || item)
      )
      toast.success("Đã chạy lại các phiếu lỗi.")
    } catch (err) {
      toast.error(err.message || "Lỗi khi thử lại các phiếu lỗi")
    } finally {
      setRetrying(false)
    }
  }

  // Trưởng khoa trả lại phiếu (Reject đơn lẻ hoặc hàng loạt - UC-FAC-04)
  const handleConfirmReject = async () => {
    const targetIds = rejectTargetIds.length > 0
      ? rejectTargetIds
      : currentForm?.id
      ? [String(currentForm.id)]
      : []
    if (targetIds.length === 0) return

    const trimmedReason = rejectReason.trim()
    if (trimmedReason.length < 10 || trimmedReason.length > 1000) {
      toast.error("ERR-027: Lý do trả lại phải từ 10 đến 1.000 ký tự.")
      return
    }

    setSubmitting(true)
    try {
      let ok = 0
      let fail = 0
      for (const fId of targetIds) {
        try {
          await reviewService.reject(fId, trimmedReason)
          ok++
        } catch {
          fail++
        }
      }
      if (ok > 0 && fail === 0) {
        toast.success(
          targetIds.length > 1
            ? `Đã trả lại hàng loạt ${ok} phiếu thành công.`
            : `Đã trả lại phiếu của sinh viên ${currentForm?.name || ""} thành công.`
        )
      } else if (ok > 0) {
        toast.error(`Đã trả lại ${ok} phiếu, thất bại ${fail} phiếu.`)
      } else {
        toast.error("Không thể trả lại các phiếu đã chọn.")
      }
      setRejectModalOpen(false)
      setRejectTargetIds([])
      setRejectReason("")

      // Cập nhật lại danh sách phiếu
      fetchForms()
    } catch (err) {
      toast.error(err.message || "Lỗi khi trả lại phiếu")
    } finally {
      setSubmitting(false)
    }
  }

  const displayTitle =
    classId === "all"
      ? "Toàn bộ phiếu cấp Khoa"
      : classNameInfo
      ? classCodeInfo
        ? `${classCodeInfo} – ${classNameInfo}`
        : `Lô lớp: ${classNameInfo}`
      : `Lô lớp #${classId || "CNTT"}`

  const subtitleText = useMemo(() => {
    if (forms.length === 0) return "Lô lớp này hiện chưa có phiếu nào"
    if (pendingForms.length > 0 && approvedForms.length > 0) {
      return `${pendingForms.length} phiếu chờ ký duyệt · ${approvedForms.length} phiếu đã ký duyệt`
    }
    if (pendingForms.length > 0) {
      return `${pendingForms.length} phiếu sẵn sàng phê duyệt cấp Khoa`
    }
    return `Đã ký duyệt toàn bộ (${approvedForms.length} phiếu) · Nhấn vào từng phiếu để xem lại bản PDF đã ký`
  }, [forms.length, pendingForms.length, approvedForms.length])

  return (
    <>
      {/* 1. HEADER THANH ĐIỀU HƯỚNG & HÀNH ĐỘNG */}
      <div className="mb-4 flex flex-col sm:flex-row sm:items-center sm:justify-between gap-3">
        <div className="flex items-center gap-2">
          <Button variant="secondary" onClick={() => navigate("/dean/batches")}>
            <ArrowLeft className="size-4 mr-1" />
            Quay lại
          </Button>
          <div className="min-w-0">
            <h1 className="text-base sm:text-lg font-semibold text-slate-800 truncate">
              {displayTitle}
            </h1>
            <p className="text-xs text-muted truncate">{subtitleText}</p>
          </div>
        </div>

        <div className="flex flex-wrap items-center gap-2 w-full sm:w-auto justify-end">
          {selected.length > 0 && pendingForms.length > 0 && (
            <Button
              variant="secondary"
              onClick={() => {
                setRejectTargetIds([...selected])
                setRejectReason("")
                setRejectModalOpen(true)
              }}
              disabled={submitting}
              className="flex-1 sm:flex-none text-rose-600 border-rose-200 hover:bg-rose-50"
            >
              <RotateCcw className="size-3.5 mr-1" />
              Trả lại ({selected.length} phiếu)
            </Button>
          )}

          {currentForm && currentForm.status === "CLASS_APPROVED" && selected.length === 0 && (
            <Button
              variant="secondary"
              onClick={() => {
                setRejectTargetIds([String(currentForm.id)])
                setRejectReason(
                  `Yêu cầu xem xét lại điểm hoặc bổ sung minh chứng cho phiếu ĐRL của ${currentForm.name}.`
                )
                setRejectModalOpen(true)
              }}
              disabled={submitting}
              className="flex-1 sm:flex-none text-rose-600 border-rose-200 hover:bg-rose-50"
            >
              <RotateCcw className="size-3.5 mr-1" />
              Trả lại phiếu này
            </Button>
          )}

          {pendingForms.length > 0 ? (
            <Button
              variant="primary"
              className="flex-1 sm:flex-none bg-brand text-white shadow-sm"
              onClick={handleOpenSignModal}
              disabled={selected.length === 0 || submitting}
              loading={submitting}
            >
              Ký duyệt lô ({selected.length}/{pendingForms.length} phiếu)
            </Button>
          ) : approvedForms.length > 0 ? (
            <div className="inline-flex items-center gap-1.5 px-3 py-2 rounded-lg bg-emerald-50 text-emerald-800 border border-emerald-200 text-xs font-semibold">
              <CheckCircle2 className="size-4 text-emerald-600 shrink-0" />
              Đã ký duyệt xong toàn bộ lô
            </div>
          ) : null}
        </div>
      </div>

      {/* 2. NỘI DUNG CHÍNH: TRẠNG THÁI RỖNG HOẶC DANH SÁCH BÊN TRÁI & CHI TIẾT BÊN PHẢI */}
      {!loading && forms.length === 0 ? (
        <Card className="p-12 text-center text-muted">
          <Layers className="mx-auto size-12 text-slate-300 mb-3" />
          <h3 className="text-base font-semibold text-slate-700">Lô lớp này hiện chưa có phiếu chờ ký hoặc đã ký</h3>
          <p className="text-sm text-slate-500 mt-1">
            Vui lòng quay lại danh sách lô hợp lệ để chọn lớp đã có phiếu chuyển lên cấp Khoa.
          </p>
          <Button
            variant="secondary"
            className="mt-4"
            onClick={() => navigate("/dean/batches")}
          >
            <ArrowLeft className="size-4 mr-1" />
            Quay lại danh sách lô
          </Button>
        </Card>
      ) : (
      <div className="grid gap-4 lg:grid-cols-[1.05fr_.95fr]">
        {/* CỘT TRÁI: TABS VÀ DANH SÁCH PHIẾU */}
        <Card className="p-0 border border-slate-200 shadow-sm flex flex-col h-[740px] overflow-hidden bg-white">
          {/* HEADER DANH SÁCH & TABS PHÂN LOẠI */}
          <div className="border-b border-line bg-slate-50/70 p-3">
            <div className="flex items-center justify-between gap-2 mb-2">
              <div className="flex items-center gap-1.5">
                <Layers className="size-4 text-brand" />
                <span className="text-sm font-bold text-slate-800">Danh sách phiếu</span>
                <span className="text-xs text-muted">({displayForms.length}/{forms.length})</span>
              </div>

              {pendingForms.length > 0 && (
                <label className="text-xs flex items-center gap-1.5 cursor-pointer font-medium text-slate-600 hover:text-slate-900 select-none">
                  <input
                    type="checkbox"
                    checked={
                      pendingForms.length > 0 &&
                      selected.length === pendingForms.length
                    }
                    onChange={(e) =>
                      setSelected(e.target.checked ? pendingForms.map((f) => String(f.id)) : [])
                    }
                    className="accent-brand size-3.5"
                  />
                  Chọn ({selected.length}/{pendingForms.length} chờ ký)
                </label>
              )}
            </div>

            {/* TABS PHÂN LOẠI: TẤT CẢ / CHỜ KÝ / ĐÃ KÝ */}
            <div className="flex items-center gap-1.5 bg-slate-200/70 p-1 rounded-lg text-xs font-semibold">
              <button
                type="button"
                onClick={() => setTab("ALL")}
                className={`flex-1 py-1.5 px-2 rounded-md transition text-center ${
                  tab === "ALL"
                    ? "bg-white text-brand shadow-sm"
                    : "text-slate-600 hover:text-slate-900"
                }`}
              >
                Tất cả ({forms.length})
              </button>
              <button
                type="button"
                onClick={() => setTab("PENDING")}
                className={`flex-1 py-1.5 px-2 rounded-md transition text-center flex items-center justify-center gap-1 ${
                  tab === "PENDING"
                    ? "bg-white text-amber-700 shadow-sm"
                    : "text-slate-600 hover:text-slate-900"
                }`}
              >
                <span>Chờ ký</span>
                <span className={`px-1.5 py-0.2 rounded-full text-[10px] font-bold ${
                  tab === "PENDING" ? "bg-amber-100 text-amber-800" : "bg-slate-300 text-slate-700"
                }`}>
                  {pendingForms.length}
                </span>
              </button>
              <button
                type="button"
                onClick={() => setTab("APPROVED")}
                className={`flex-1 py-1.5 px-2 rounded-md transition text-center flex items-center justify-center gap-1 ${
                  tab === "APPROVED"
                    ? "bg-white text-emerald-700 shadow-sm"
                    : "text-slate-600 hover:text-slate-900"
                }`}
              >
                <span>Đã ký số</span>
                <span className={`px-1.5 py-0.2 rounded-full text-[10px] font-bold ${
                  tab === "APPROVED" ? "bg-emerald-100 text-emerald-800" : "bg-slate-300 text-slate-700"
                }`}>
                  {approvedForms.length}
                </span>
              </button>
            </div>

            {/* Ô TÌM KIẾM & 2 CHIP LỌC NHANH (BUG 09) */}
            <div className="mt-2.5 space-y-2">
              <div className="relative">
                <Search className="size-3.5 text-slate-400 absolute left-2.5 top-1/2 -translate-y-1/2" />
                <input
                  type="text"
                  value={searchQuery}
                  onChange={(e) => setSearchQuery(e.target.value)}
                  placeholder="Tìm theo Tên hoặc Mã sinh viên..."
                  className="w-full rounded-lg border border-line bg-white pl-8 pr-3 py-1.5 text-xs outline-none focus:border-brand"
                />
              </div>
              <div className="flex flex-wrap items-center gap-1.5">
                <button
                  type="button"
                  onClick={() => setOnlyDiff((prev) => !prev)}
                  className={`inline-flex items-center gap-1.5 rounded-full border px-2.5 py-1 text-[11px] font-medium transition cursor-pointer ${
                    onlyDiff
                      ? "border-amber-400 bg-amber-50 text-amber-800"
                      : "border-line bg-white text-slate-600 hover:bg-slate-50"
                  }`}
                >
                  <span className="size-1.5 rounded-full bg-amber-500" />
                  Chỉ phiếu có chênh lệch
                </button>
                <button
                  type="button"
                  onClick={() => setOnlyLowRank((prev) => !prev)}
                  className={`inline-flex items-center gap-1.5 rounded-full border px-2.5 py-1 text-[11px] font-medium transition cursor-pointer ${
                    onlyLowRank
                      ? "border-rose-400 bg-rose-50 text-rose-800"
                      : "border-line bg-white text-slate-600 hover:bg-slate-50"
                  }`}
                >
                  <span className="size-1.5 rounded-full bg-rose-500" />
                  Chỉ Yếu/Kém
                </button>
              </div>
            </div>
          </div>

          {/* DANH SÁCH CUỘN */}
          <div className="flex-1 overflow-auto divide-y divide-line">
            {loading ? (
              <div className="p-12 text-center text-muted">
                <div className="animate-spin inline-block size-6 border-2 border-brand border-t-transparent rounded-full mb-2" />
                <p className="text-xs">Đang tải danh sách phiếu...</p>
              </div>
            ) : displayForms.length === 0 ? (
              <div className="p-12 text-center text-muted">
                {tab === "PENDING" && approvedForms.length > 0 ? (
                  <>
                    <CheckCircle2 className="mx-auto size-12 text-emerald-500 mb-2" />
                    <h3 className="text-sm font-semibold text-slate-700">Tất cả phiếu đã được ký duyệt</h3>
                    <p className="text-xs text-slate-400 mt-1">Không còn phiếu nào chờ phê duyệt trong lô này.</p>
                    <Button
                      variant="secondary"
                      className="mt-4 text-xs font-semibold text-emerald-700 border-emerald-200 hover:bg-emerald-50"
                      onClick={() => setTab("APPROVED")}
                    >
                      Xem {approvedForms.length} phiếu đã ký duyệt
                    </Button>
                  </>
                ) : (
                  <>
                    <FileText className="mx-auto size-10 text-slate-300 mb-2" />
                    <h3 className="text-sm font-semibold text-slate-600">Không có phiếu nào</h3>
                    <p className="text-xs text-slate-400 mt-1">Không tìm thấy phiếu nào phù hợp với bộ lọc hiện tại.</p>
                  </>
                )}
              </div>
            ) : (
              displayForms.map((item) => {
                const isPending = item.status === "CLASS_APPROVED"
                const isApproved = item.status === "DEAN_APPROVED"
                const isSelectedForBatch = selected.includes(String(item.id))
                const isActive = currentForm?.id === item.id

                return (
                  <div
                    key={item.id}
                    onClick={() => setSelectedFormId(item.id)}
                    className={`flex items-center justify-between p-3.5 cursor-pointer transition select-none ${
                      isActive
                        ? "bg-brand-soft/40 border-l-4 border-l-brand"
                        : "hover:bg-slate-50"
                    }`}
                  >
                    <div className="flex items-center gap-3 min-w-0">
                      {isPending ? (
                        <input
                          type="checkbox"
                          checked={isSelectedForBatch}
                          onClick={(e) => e.stopPropagation()}
                          onChange={() => {
                            setSelected((prev) =>
                              prev.includes(String(item.id))
                                ? prev.filter((x) => x !== String(item.id))
                                : [...prev, String(item.id)]
                            )
                          }}
                          className="accent-brand size-4 cursor-pointer shrink-0"
                        />
                      ) : (
                        <div className="size-4 flex items-center justify-center shrink-0">
                          <CheckCircle2 className="size-4 text-emerald-600" />
                        </div>
                      )}
                      <div className="min-w-0">
                        <b className="text-sm text-slate-800 block truncate">{item.name}</b>
                        <small className="text-xs text-muted font-mono block truncate">
                          {item.code} · {item.className || classNameInfo}
                        </small>
                      </div>
                    </div>

                    <div className="text-right shrink-0 ml-2">
                      {(() => {
                        const svScore = item.score != null ? Number(item.score) : 0
                        const clScore = item.classScore != null ? Number(item.classScore) : svScore
                        const hasDiff = item.score != null && item.classScore != null && svScore !== clScore
                        const rankLabel = getRankLabel(clScore)
                        return (
                          <>
                            <div className="flex items-center justify-end gap-1.5 text-xs">
                              {hasDiff && (
                                <span
                                  className="size-2 rounded-full bg-amber-500 shrink-0"
                                  title={`Chênh lệch điểm: SV ${svScore}đ vs Lớp ${clScore}đ`}
                                />
                              )}
                              <span className="text-slate-500 font-medium">
                                SV: <b className="text-slate-700">{svScore}đ</b>
                              </span>
                              <span className="text-slate-300">|</span>
                              <span className="font-bold text-brand">
                                Lớp: {clScore}đ
                              </span>
                            </div>
                            <div className="flex items-center justify-end gap-1.5 mt-0.5">
                              <span className="text-[10px] font-medium text-slate-500">
                                {rankLabel}
                              </span>
                              {isApproved ? (
                                <span className="inline-flex items-center gap-1 rounded-full bg-emerald-50 px-2 py-0.5 text-[11px] font-semibold text-emerald-700 border border-emerald-200">
                                  <CheckCircle2 className="size-3" /> Đã ký số
                                </span>
                              ) : (
                                <span className="inline-flex items-center gap-1 rounded-full bg-amber-50 px-2 py-0.5 text-[11px] font-semibold text-amber-700 border border-amber-200">
                                  <Clock className="size-3" /> Chờ ký
                                </span>
                              )}
                            </div>
                          </>
                        )
                      })()}
                    </div>
                  </div>
                )
              })
            )}
          </div>
        </Card>

        {/* CỘT PHẢI: 4 TAB NGHIỆP VỤ (CHẤM ĐIỂM, MINH CHỨNG, NHẬN XÉT LỚP, XEM TRƯỚC PDF) */}
        <div className="flex flex-col">
          <div className="mb-3 flex flex-wrap items-center justify-between border-b border-line pb-2 gap-2">
            <div className="flex items-center gap-1.5 bg-slate-100 p-1 rounded-lg text-xs font-semibold">
              {[
                { key: "SCORES", label: "Chấm điểm", icon: ClipboardList },
                { key: "PROOFS", label: "Minh chứng", icon: Paperclip },
                { key: "COMMENTS", label: "Nhận xét lớp", icon: MessageSquare },
                { key: "PREVIEW", label: "Bản xem trước PDF", icon: Eye },
              ].map((t) => {
                const TabIcon = t.icon
                return (
                  <button
                    key={t.key}
                    type="button"
                    onClick={() => setRightTab(t.key)}
                    className={`inline-flex items-center gap-1.5 px-2.5 py-1.5 rounded-md transition cursor-pointer ${
                      rightTab === t.key
                        ? "bg-white text-brand shadow-xs"
                        : "text-slate-600 hover:text-slate-900"
                    }`}
                  >
                    <TabIcon className="size-3.5" />
                    <span>{t.label}</span>
                  </button>
                )
              })}
            </div>
            {currentForm && (
              <div className="flex items-center gap-2">
                {currentForm?.status === "DEAN_APPROVED" && (
                  <span className="inline-flex items-center gap-1 rounded-full bg-emerald-50 px-2 py-0.5 text-xs font-semibold text-emerald-700 border border-emerald-200">
                    <CheckCircle2 className="size-3" /> Đã ký số cấp Khoa
                  </span>
                )}
                <span className="text-xs text-muted">
                  Đang xem: <b>{currentForm.name}</b> ({currentForm.code})
                </span>
              </div>
            )}
          </div>

          {loadingDetail ? (
            <div className="p-20 text-center text-muted bg-white border border-slate-200 rounded-xl shadow-sm">
              <div className="animate-spin inline-block size-8 border-3 border-brand border-t-transparent rounded-full mb-3" />
              <p className="text-xs">Đang nạp dữ liệu chi tiết phiếu & chữ ký số...</p>
            </div>
          ) : currentForm ? (
            rightTab === "SCORES" ? (
              <Card className="p-0 overflow-hidden border border-slate-200 max-h-[700px] flex flex-col">
                <div className="flex items-center justify-between border-b border-line bg-slate-50 px-4 py-3 text-xs">
                  <span>
                    Tổng SV tự chấm: <b className="text-slate-800">{activeDetail?.studentTotal ?? currentForm?.score ?? 0}đ</b>
                  </span>
                  <span>
                    Tổng Cán bộ lớp duyệt: <b className="text-brand">{activeDetail?.classTotal ?? currentForm?.classScore ?? 0}đ</b>
                  </span>
                </div>
                <div className="overflow-auto flex-1">
                  <table className="w-full text-left text-xs">
                    <thead className="bg-canvas text-slate-600 border-b border-line sticky top-0">
                      <tr>
                        <th className="px-3 py-2">Tiêu chí</th>
                        <th className="px-2 py-2 text-center">Tối đa</th>
                        <th className="px-2 py-2 text-center">SV chấm</th>
                        <th className="px-2 py-2 text-center">Lớp duyệt</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-line">
                      {(activeDetail?.details || []).map((d) => {
                        const sv = d.studentScore != null ? Number(d.studentScore) : 0
                        const cl = d.classScore != null ? Number(d.classScore) : sv
                        const diff = sv !== cl
                        return (
                          <tr key={d.criteriaId || d.criteriaCode} className={diff ? "bg-amber-50/40" : ""}>
                            <td className="px-3 py-2 text-slate-800 font-medium">{d.title || d.criteriaCode}</td>
                            <td className="px-2 py-2 text-center text-slate-500">{d.maxScore ?? "—"}</td>
                            <td className="px-2 py-2 text-center font-mono">{sv}</td>
                            <td className={`px-2 py-2 text-center font-mono font-bold ${diff ? "text-amber-700" : "text-brand"}`}>
                              {cl}
                            </td>
                          </tr>
                        )
                      })}
                    </tbody>
                  </table>
                </div>
              </Card>
            ) : rightTab === "PROOFS" ? (
              <Card className="p-4 border border-slate-200 max-h-[700px] overflow-auto space-y-3">
                {(() => {
                  const allProofs = (activeDetail?.details || []).flatMap((d) =>
                    parseProofItems(d.proofUrl).map((p) => ({
                      ...p,
                      criteriaTitle: d.title || d.criteriaCode,
                    }))
                  )
                  if (allProofs.length === 0) {
                    return <p className="py-12 text-center text-xs text-muted">Sinh viên không đính kèm tệp minh chứng nào.</p>
                  }
                  return allProofs.map((p, idx) => (
                    <div
                      key={`${p.url}_${idx}`}
                      className="flex items-center justify-between gap-3 rounded-lg border border-line bg-slate-50/60 p-3 text-xs"
                    >
                      <div className="min-w-0">
                        <p className="font-semibold text-slate-800 truncate">{p.name}</p>
                        <p className="text-[11px] text-muted truncate">{p.criteriaTitle}</p>
                      </div>
                      <Button
                        variant="secondary"
                        className="h-7 px-2.5 text-xs shrink-0"
                        onClick={() => setPreviewProof(p)}
                      >
                        <Eye className="size-3.5 mr-1" />
                        Xem
                      </Button>
                    </div>
                  ))
                })()}
              </Card>
            ) : rightTab === "COMMENTS" ? (
              <Card className="p-4 border border-slate-200 max-h-[700px] overflow-auto space-y-3">
                <div className="rounded-lg bg-slate-50 border border-line p-3 text-xs text-slate-700">
                  <p>
                    Người thẩm định cấp lớp: <b>{activeDetail?.classLeaderName || "Cán bộ lớp"}</b>
                  </p>
                </div>
                {(() => {
                  const commented = (activeDetail?.details || []).filter(
                    (d) => (d.classNote && d.classNote.trim()) || (d.studentNote && d.studentNote.trim())
                  )
                  if (commented.length === 0) {
                    return <p className="py-10 text-center text-xs text-muted">Chưa có nhận xét chi tiết nào theo tiêu chí.</p>
                  }
                  return commented.map((d) => (
                    <div key={d.criteriaId || d.criteriaCode} className="rounded-lg border border-line p-3 text-xs space-y-1">
                      <p className="font-semibold text-slate-800">{d.title || d.criteriaCode}</p>
                      {d.studentNote && (
                        <p className="text-slate-600">
                          <b>Ghi chú SV:</b> {d.studentNote}
                        </p>
                      )}
                      {d.classNote && (
                        <p className="text-brand">
                          <b>Nhận xét lớp:</b> {d.classNote}
                        </p>
                      )}
                    </div>
                  ))
                })()}
              </Card>
            ) : (
            <PdfViewer
              user={{
                fullName: activeDetail?.studentName || currentForm?.name || "Sinh viên",
                userID: activeDetail?.studentCode || currentForm?.code || "—",
                userCode: activeDetail?.studentCode || currentForm?.code || "—",
                className: activeDetail?.className || currentForm?.className || classNameInfo || "—",
                majorName: activeDetail?.majorName || "—",
                facultyName: activeDetail?.departmentName || "—",
                academicCohort: activeDetail?.academicCohort || "—",
                dob: activeDetail?.dob || "",
              }}
              semesterName={activeDetail?.semesterName || "Học kỳ 1"}
              academicYear={activeDetail?.academicYear || ""}
              scores={
                activeDetail?.details
                  ? Object.fromEntries(activeDetail.details.map((d) => [d.criteriaCode, d.studentScore]))
                  : {}
              }
              classScores={
                activeDetail?.details
                  ? Object.fromEntries(activeDetail.details.map((d) => [d.criteriaCode, d.classScore]))
                  : {}
              }
              studentTotal={activeDetail?.studentTotal ?? currentForm?.score ?? 0}
              classTotal={activeDetail?.classTotal ?? currentForm?.classScore ?? 0}
              studentSignature={activeDetail?.studentSignature}
              classSignature={activeDetail?.classSignature}
              classLeaderName={activeDetail?.classLeaderName || "Lớp trưởng"}
              deanSignature={
                activeDetail?.deanSignature ||
                ((currentForm?.status === "DEAN_APPROVED" || activeDetail?.status === "DEAN_APPROVED")
                  ? (deanSig || null)
                  : null)
              }
              deanName={activeDetail?.deanName || user?.fullName || "Trưởng Khoa CNTT"}
            />
            )
          ) : (
            <div className="p-20 text-center text-muted bg-white border border-slate-200 rounded-xl shadow-sm">
              <FileText className="mx-auto size-12 text-slate-300 mb-2" />
              <p className="text-sm font-medium text-slate-600">Chưa chọn phiếu nào</p>
              <p className="text-xs text-slate-400 mt-1">Chọn một phiếu từ danh sách bên trái để xem lại bản PDF.</p>
            </div>
          )}
        </div>
      </div>
      )}

      <EvidenceViewer proof={previewProof} onClose={() => setPreviewProof(null)} />

      {/* 3. MODAL TRẢ LẠI PHIẾU CỦA TRƯỞNG KHOA */}
      <Modal
        open={rejectModalOpen}
        title={
          rejectTargetIds.length > 1
            ? `Trả lại hàng loạt (${rejectTargetIds.length} phiếu)`
            : `Trả lại phiếu: ${currentForm?.name || ""}`
        }
        onClose={() => setRejectModalOpen(false)}
        footer={
          <div className="flex items-center justify-end gap-2">
            <Button variant="secondary" onClick={() => setRejectModalOpen(false)} disabled={submitting}>
              Hủy
            </Button>
            <Button
              variant="danger"
              onClick={handleConfirmReject}
              loading={submitting}
              className="bg-rose-600 text-white"
            >
              Xác nhận trả lại
            </Button>
          </div>
        }
      >
        <div className="space-y-4">
          <div className="flex items-start gap-3 rounded-lg bg-rose-50 p-3 text-rose-800 border border-rose-200">
            <AlertTriangle className="size-5 shrink-0 text-rose-600 mt-0.5" />
            <div className="text-xs leading-relaxed">
              <p className="font-semibold text-rose-900">Xác nhận chuyển trả phiếu về cấp trước</p>
              <p className="mt-0.5 text-rose-700">
                Phiếu của sinh viên <strong>{currentForm?.name}</strong> sẽ được chuyển về trạng thái <strong>TRẢ LẠI (REJECTED)</strong>.
                Sinh viên và Cán bộ lớp sẽ nhận được thông báo kèm lý do cụ thể để hoàn thiện lại.
              </p>
            </div>
          </div>

          <Textarea
            label="Lý do trả lại phiếu (Bắt buộc)"
            value={rejectReason}
            onChange={(e) => setRejectReason(e.target.value)}
            placeholder="Nhập lý do chi tiết (ví dụ: Thiếu minh chứng cho tiêu chí 1.2, điểm tự chấm chưa phù hợp...)"
            rows={4}
            maxLength={1000}
          />
        </div>
      </Modal>

      {/* 4. MODAL XÁC NHẬN KÝ DUYỆT LÔ */}
      <SignConfirmModal
        open={sign}
        level={3}
        userName={user?.fullName || "Trưởng Khoa"}
        signatureImage={deanSig}
        onNavigateToSignature={() => navigate("/dean/signature")}
        summary={`${selected.length} phiếu thuộc ${displayTitle}`}
        onClose={() => setSign(false)}
        onConfirm={handleConfirmBatchSign}
      />

      {/* 5. TIẾN TRÌNH KÝ DUYỆT LÔ */}
      <Modal open={progress} title="Tiến trình ký duyệt lô" wide onClose={() => {}}>
        <BatchSignProgress
          count={selected.length}
          results={batchResults}
          processing={submitting}
          retrying={retrying}
          onRetryFailed={handleRetryFailed}
          onClose={() => {
            setProgress(false)
            setSelected([])
            fetchForms(true) // Tự động load lại và chuyển sang tab Đã ký duyệt
          }}
        />
      </Modal>
    </>
  )
}
