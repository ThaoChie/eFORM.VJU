import { ArrowLeft, ChevronLeft, ChevronRight, ExternalLink, FileText, Paperclip, AlertCircle, AlertTriangle, ShieldAlert, Save } from "lucide-react"
import { useEffect, useMemo, useState } from "react"
import { useNavigate, useParams } from "react-router-dom"
import { toast } from "react-hot-toast"
import { rankScore } from "../../common/constants/index.js"
import { useAuthStore } from "../../stores/useAuthStore"
import { useReviewStore } from "../../stores/useReviewStore"
import { reviewService } from "../../services/review-service"
import { OFFICIAL_DRL_2026_BLOCKS } from "../../services/submission-service"
import { getProofUrl } from "../../lib/axios/client"
import SignConfirmModal from "../../components/signature/SignConfirmModal"
import PdfViewer from "../../components/ui/PdfViewer"
import StatusTag from "../../components/ui/StatusTag"
import EvidenceViewer from "../../components/ui/EvidenceViewer"
import {
  Button,
  Card,
  IconButton,
  Input,
  Modal,
  Textarea,
} from "../../components/ui/Primitives"

export default function ReviewDetailPage() {
  const { id } = useParams()
  const navigate = useNavigate()
  const { items, approve, removeForm } = useReviewStore()

  const [loading, setLoading] = useState(true)
  const [detail, setDetail] = useState(null)
  const [scores, setScores] = useState({})
  const [notes, setNotes] = useState({})
  const [comment, setComment] = useState("")
  const [rejectReasonText, setRejectReasonText] = useState("")
  const [error, setError] = useState("")
  const [signModalOpen, setSignModalOpen] = useState(false)
  const [rejectModalOpen, setRejectModalOpen] = useState(false)
  const [activeTab, setActiveTab] = useState("proofs") // 'proofs' | 'pdf'
  const [submitting, setSubmitting] = useState(false)
  const [savingDraft, setSavingDraft] = useState(false)
  const [isDirty, setIsDirty] = useState(false)
  const [pendingNavPath, setPendingNavPath] = useState(null)
  const [previewProof, setPreviewProof] = useState(null)

  const authUser = useAuthStore((s) => s.user)

  const handleViewProof = (p) => {
    if (!p) return
    const resolvedUrl = p.url ? getProofUrl(p.url) : ""
    setPreviewProof({
      ...p,
      url: resolvedUrl || p.url || p.dataUrl,
      dataUrl: p.dataUrl,
    })
  }

  // Current logged in user
  const currentUser = useMemo(() => {
    if (authUser) return authUser
    try {
      return JSON.parse(localStorage.getItem("user") || "{}")
    } catch {
      return {}
    }
  }, [authUser])

  // Class leader signature
  const classLeaderSig = useMemo(() => {
    return (
      (currentUser?.id ? localStorage.getItem(`user_signature_${currentUser.id}`) : null) ||
      currentUser?.signatureSpecimenUrl ||
      null
    )
  }, [currentUser])

  // Conflict of interest check (BUS-CLS02-04)
  const isSelfForm = useMemo(() => {
    if (!currentUser?.id || !detail) return false
    const sId = detail.studentId || detail.student?.id
    const sCode = (detail.studentCode || detail.student?.userCode || "").trim().toLowerCase()
    const myCode = (currentUser.userCode || currentUser.code || "").trim().toLowerCase()
    const myId = String(currentUser.id)
    return Boolean(
      detail.isSelfReview ||
      (sId && String(sId) === myId) ||
      (myCode && sCode && sCode === myCode)
    )
  }, [currentUser, detail])

  // Load form details from backend
  useEffect(() => {
    let isMounted = true
    const fetchForm = async () => {
      setLoading(true)
      try {
        const res = await reviewService.getDetail(id)
        if (!isMounted) return
        setDetail(res)

        const initialScores = {}
        const initialNotes = {}
        if (Array.isArray(res?.details)) {
          res.details.forEach((d) => {
            const key = d.criteriaCode || String(d.criteriaId)
            const stScore = d.studentScore != null ? Number(d.studentScore) : 0
            const clScore = d.classScore != null ? Number(d.classScore) : stScore
            initialScores[key] = clScore
            if (d.studentNote || d.classNote) {
              initialNotes[key] = d.classNote || d.studentNote || ""
            }
          })
        }
        setScores(initialScores)
        setNotes(initialNotes)
        setIsDirty(false)
      } catch (err) {
        if (err?.response?.status === 403) {
          navigate("/403", { replace: true })
          return
        }
        console.error("Lỗi khi tải chi tiết phiếu:", err)
        toast.error(err.message || "Không thể tải chi tiết phiếu đánh giá")
      } finally {
        if (isMounted) setLoading(false)
      }
    }

    if (id) {
      fetchForm()
    }
    return () => {
      isMounted = false
    }
  }, [id])

  // Canonical template order to synchronize criteria order 100% with Student ComposePage
  const templateCritOrder = useMemo(() => {
    let layout = OFFICIAL_DRL_2026_BLOCKS
    if (detail?.templateLayoutJson) {
      try {
        const parsed =
          typeof detail.templateLayoutJson === "string"
            ? JSON.parse(detail.templateLayoutJson)
            : detail.templateLayoutJson
        if (Array.isArray(parsed) && parsed.length > 0) layout = parsed
        else if (Array.isArray(parsed?.blocks) && parsed.blocks.length > 0) layout = parsed.blocks
      } catch {}
    }
    const orderMap = new Map()
    let idx = 0
    if (Array.isArray(layout)) {
      layout.forEach((g) => {
        if (Array.isArray(g.children)) {
          g.children.forEach((c) => {
            if (c.fieldCode) orderMap.set(c.fieldCode, idx)
            if (c.id) orderMap.set(String(c.id), idx)
            idx++
          })
        }
      })
    }
    return orderMap
  }, [detail?.templateLayoutJson])

  // Flattened and strictly sorted criteria list matching student compose structure
  const criteriaList = useMemo(() => {
    if (!detail?.details || !Array.isArray(detail.details)) return []
    const list = [...detail.details]
    list.sort((a, b) => {
      const keyA = a.criteriaCode || String(a.criteriaId || "")
      const keyB = b.criteriaCode || String(b.criteriaId || "")
      const orderA = templateCritOrder.has(keyA) ? templateCritOrder.get(keyA) : 9999
      const orderB = templateCritOrder.has(keyB) ? templateCritOrder.get(keyB) : 9999
      if (orderA !== orderB) return orderA - orderB
      return (a.title || keyA).localeCompare(b.title || keyB, undefined, { numeric: true })
    })
    return list
  }, [detail, templateCritOrder])

  // Parse proofs from detail items
  const allProofs = useMemo(() => {
    const list = []
    criteriaList.forEach((c) => {
      if (c.proofUrl) {
        try {
          const parsed = JSON.parse(c.proofUrl)
          if (Array.isArray(parsed)) {
            parsed.forEach((p, idx) => {
              const urlVal = typeof p === "string" ? p : (p.url || p.dataUrl)
              const dataUrlVal = typeof p === "object" ? p.dataUrl : null
              list.push({
                criteriaCode: c.criteriaCode,
                criteriaTitle: c.title,
                url: urlVal,
                dataUrl: dataUrlVal,
                name: typeof p === "string" ? (p.split("/").pop() || `Minh chứng ${idx + 1}`) : p.name,
              })
            })
          } else {
            list.push({
              criteriaCode: c.criteriaCode,
              criteriaTitle: c.title,
              url: parsed,
              name: "Minh chứng",
            })
          }
        } catch {
          c.proofUrl.split(",").filter(Boolean).forEach((u, idx) => {
            const clean = u.trim()
            list.push({
              criteriaCode: c.criteriaCode,
              criteriaTitle: c.title,
              url: clean,
              name: clean.split("/").pop() || `Minh chứng ${idx + 1}`,
            })
          })
        }
      }
    })
    return list
  }, [criteriaList])

  // Count proofs per criteriaCode for DIS-CLS03-02 warning
  const proofCountByCode = useMemo(() => {
    const map = {}
    allProofs.forEach((p) => {
      if (p.criteriaCode) {
        map[p.criteriaCode] = (map[p.criteriaCode] || 0) + 1
      }
    })
    return map
  }, [allProofs])

  // Prev/Next form navigation in queue (UC-CLS-03 2a)
  const currentQueueIdx = useMemo(
    () => items.findIndex((it) => String(it.id) === String(id)),
    [items, id]
  )
  const prevFormId = currentQueueIdx > 0 ? items[currentQueueIdx - 1]?.id : null
  const nextFormId =
    currentQueueIdx >= 0 && currentQueueIdx < items.length - 1
      ? items[currentQueueIdx + 1]?.id
      : null

  const requestNavigate = (path) => {
    if (isDirty && detail?.status === "SUBMITTED") {
      setPendingNavPath(path)
    } else {
      navigate(path)
    }
  }

  const buildPayloadDetails = () =>
    criteriaList.map((c) => {
      const key = c.criteriaCode || String(c.criteriaId)
      return {
        criteriaId: c.criteriaId,
        criteriaCode: c.criteriaCode,
        classScore: Number(scores[key] || 0),
        note: notes[key] || null,
      }
    })

  // Save draft review keeping SUBMITTED status (UC-CLS-03 7a)
  const handleSaveClassDraft = async () => {
    if (isSelfForm || detail?.status !== "SUBMITTED") return
    if (total > 100) {
      toast.error("Tổng điểm đánh giá cấp lớp không được vượt quá 100 điểm.")
      return
    }
    setSavingDraft(true)
    try {
      await reviewService.saveClassDraft(id, { details: buildPayloadDetails() })
      setIsDirty(false)
      toast.success("Đã lưu nháp chấm điểm cấp lớp.")
    } catch (err) {
      toast.error(err.message || "Lỗi khi lưu nháp chấm điểm")
    } finally {
      setSavingDraft(false)
    }
  }

  // Total class score calculation (BR-01: clamped per group maxScore, grand total <= 100)
  const total = useMemo(() => {
    const scoreByCode = {}
    Object.entries(scores).forEach(([k, v]) => {
      scoreByCode[k] = Number(v || 0)
    })

    let layoutGroups = null
    if (detail?.templateLayoutJson) {
      try {
        const parsed =
          typeof detail.templateLayoutJson === "string"
            ? JSON.parse(detail.templateLayoutJson)
            : detail.templateLayoutJson
        if (Array.isArray(parsed)) layoutGroups = parsed
        else if (Array.isArray(parsed?.blocks)) layoutGroups = parsed.blocks
        else if (Array.isArray(parsed?.fields)) layoutGroups = parsed.fields
      } catch {
        layoutGroups = null
      }
    }

    if (Array.isArray(layoutGroups) && layoutGroups.length > 0) {
      let grandTotal = 0
      const accounted = new Set()
      layoutGroups.forEach((group) => {
        if (Array.isArray(group.children) && group.children.length > 0) {
          let rawGroup = 0
          group.children.forEach((child) => {
            const code = child.fieldCode || child.criteriaCode || child.code
            if (code) {
              accounted.add(code)
              rawGroup += Number(scoreByCode[code] || 0)
            }
          })
          const gMax = Number(group.maxScore)
          const clamped =
            group.calculationMode !== "RAW_SUM" && gMax > 0
              ? Math.min(rawGroup, gMax)
              : rawGroup
          grandTotal += clamped
        } else {
          const code = group.fieldCode || group.criteriaCode || group.code
          if (code) {
            accounted.add(code)
            grandTotal += Number(scoreByCode[code] || 0)
          }
        }
      })

      Object.entries(scoreByCode).forEach(([code, val]) => {
        if (!accounted.has(code)) grandTotal += val
      })
      return Math.min(100, Math.max(0, grandTotal))
    }

    const fallbackCaps = { score_1_: 20, score_2_: 25, score_3_: 20, score_4_: 25, score_5_: 10 }
    const groupSums = {}
    let ungrouped = 0
    Object.entries(scoreByCode).forEach(([code, val]) => {
      const prefix = Object.keys(fallbackCaps).find((p) => code.startsWith(p))
      if (prefix) {
        groupSums[prefix] = (groupSums[prefix] || 0) + val
      } else {
        ungrouped += val
      }
    })
    let grandTotal = ungrouped
    Object.entries(groupSums).forEach(([prefix, sum]) => {
      grandTotal += Math.min(sum, fallbackCaps[prefix])
    })
    return Math.min(100, Math.max(0, grandTotal))
  }, [scores, detail?.templateLayoutJson])

  // Count criteria adjusted by class leader
  const changedCount = useMemo(() => {
    let count = 0
    criteriaList.forEach((c) => {
      const key = c.criteriaCode || String(c.criteriaId)
      const stScore = c.studentScore != null ? Number(c.studentScore) : 0
      const clScore = scores[key] != null ? Number(scores[key]) : 0
      if (clScore !== stScore) count++
    })
    return count
  }, [criteriaList, scores])

  // Handle Approve button click
  const handleOpenSignModal = () => {
    if (isSelfForm) {
      toast.error("Theo quy định BUS-CLS02-04, cán bộ lớp không thể tự thẩm định phiếu của chính mình")
      return
    }

    if (total > 100) {
      setError("Tổng điểm đánh giá cấp lớp không được vượt quá 100 điểm.")
      toast.error("Tổng điểm không được vượt quá 100 điểm")
      return
    }

    if (!classLeaderSig) {
      toast.error("Bạn chưa có chữ ký số. Vui lòng thiết lập chữ ký trước khi duyệt.")
      navigate("/class-leader/signature")
      return
    }
    if (!comment.trim() || comment.trim().length < 10) {
      const msg = "ERR-026: Vui lòng nhập nhận xét đánh giá từ 10 đến 1.000 ký tự."
      setError(msg)
      toast.error(msg)
      return
    }

    setError("")
    setSignModalOpen(true)
  }

  // Confirm approve & digital signature
  const handleConfirmApprove = async (sigImage) => {
    const finalSig = sigImage || classLeaderSig || "CLASS_LEADER_SIGNED"
    setSubmitting(true)
    try {
      await reviewService.classApprove(id, {
        details: buildPayloadDetails(),
        signatureBase64: finalSig,
        note: comment || "Cấp lớp đã thẩm định và xác nhận điểm rèn luyện",
      })

      approve(id)
      setSignModalOpen(false)
      toast.success("Đã ký và phê duyệt phiếu ĐRL thành công!")
      navigate("/class-leader/review")
    } catch (err) {
      toast.error(err.message || "Lỗi khi phê duyệt phiếu")
    } finally {
      setSubmitting(false)
    }
  }

  // Confirm rejection
  const handleConfirmReject = async () => {
    if (isSelfForm) {
      toast.error("Theo quy định BUS-CLS02-04, cán bộ lớp không thể tự từ chối phiếu của chính mình")
      return
    }

    if (!rejectReasonText.trim() || rejectReasonText.trim().length < 10) {
      toast.error("ERR-027: Lý do trả lại phải từ 10 đến 1.000 ký tự.")
      return
    }

    setSubmitting(true)
    try {
      await reviewService.reject(id, rejectReasonText.trim())
      removeForm(id)
      setRejectModalOpen(false)
      toast.success("Đã trả lại phiếu cho sinh viên hoàn thiện lại.")
      navigate("/class-leader/review")
    } catch (err) {
      toast.error(err.message || "Lỗi khi trả lại phiếu")
    } finally {
      setSubmitting(false)
    }
  }

  if (loading) {
    return (
      <div className="flex h-96 items-center justify-center">
        <div className="text-center text-muted">
          <div className="animate-spin inline-block size-8 border-3 border-brand border-t-transparent rounded-full mb-3" />
          <p>Đang tải dữ liệu phiếu đánh giá...</p>
        </div>
      </div>
    )
  }

  if (!detail) {
    return (
      <div className="rounded-xl border border-line bg-white p-12 text-center text-muted">
        <AlertCircle className="mx-auto size-12 text-slate-300 mb-3" />
        <h3 className="text-base font-semibold text-slate-700">Không tìm thấy phiếu</h3>
        <p className="mt-1 text-sm text-slate-500">Phiếu đánh giá không tồn tại hoặc bạn không có quyền xem.</p>
        <Button className="mt-4" onClick={() => navigate("/class-leader/review")}>
          Quay lại danh sách
        </Button>
      </div>
    )
  }

  return (
    <>
      {/* HEADER / NAVIGATION (RESPONSIVE FLEX-COL TO SM:FLEX-ROW) */}
      <div className="mb-4 flex flex-col sm:flex-row sm:items-center sm:justify-between gap-3">
        <div className="flex items-center gap-3">
          <Button variant="secondary" onClick={() => requestNavigate("/class-leader/review")}>
            <ArrowLeft className="size-4 mr-1" />
            Quay lại
          </Button>
          <div className="min-w-0">
            <div className="flex flex-wrap items-center gap-2">
              <h1 className="text-base sm:text-lg font-bold text-slate-800 truncate">{detail.studentName}</h1>
              <StatusTag status={detail.status} />
            </div>
            <p className="text-xs text-muted font-mono mt-0.5 truncate">
              Mã SV: {detail.studentCode} · Lớp: {detail.className || "Chưa rõ"}
            </p>
          </div>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <span className="text-xs font-semibold text-slate-500 bg-slate-100 px-3 py-1.5 rounded-lg border border-slate-200">
            {detail.semesterName || "Học kỳ đánh giá"}
          </span>
          {(prevFormId || nextFormId) && (
            <div className="flex items-center gap-1">
              <Button
                variant="secondary"
                disabled={!prevFormId}
                onClick={() => prevFormId && requestNavigate(`/class-leader/review/${prevFormId}`)}
              >
                <ChevronLeft className="size-4" />
                Phiếu trước
              </Button>
              <Button
                variant="secondary"
                disabled={!nextFormId}
                onClick={() => nextFormId && requestNavigate(`/class-leader/review/${nextFormId}`)}
              >
                Phiếu sau
                <ChevronRight className="size-4" />
              </Button>
            </div>
          )}
        </div>
      </div>

      {/* CẢNH BÁO XUNG ĐỘT LỢI ÍCH (BUS-CLS02-04) */}
      {isSelfForm && (
        <div className="mb-4 rounded-xl border border-amber-300 bg-amber-50 p-4 text-amber-900 flex items-start gap-3 shadow-xs">
          <ShieldAlert className="size-5 text-amber-600 shrink-0 mt-0.5" />
          <div className="text-sm">
            <p className="font-bold">Quy định tránh xung đột lợi ích (BUS-CLS02-04)</p>
            <p className="mt-1 text-xs text-amber-800 leading-relaxed">
              Phiếu rèn luyện này là của chính bạn. Theo quy định hệ thống, Cán bộ lớp tuyệt đối không thể tự thẩm định hoặc phê duyệt phiếu của chính mình. Phiếu này sẽ được thẩm định bởi Cán bộ lớp khác (Lớp phó/Bí thư).
            </p>
          </div>
        </div>
      )}

      {/* MAIN TWO-COLUMN CONTENT */}
      <div className="grid gap-4 lg:grid-cols-[1.2fr_.8fr]">
        {/* LEFT COLUMN: CRITERIA LIST & SCORING */}
        <Card className="p-0 overflow-hidden border border-slate-200 shadow-2xs">
          <div className="grid grid-cols-[1fr_80px_90px] gap-2 bg-slate-100/80 px-4 py-3 text-xs font-bold text-slate-600 border-b border-slate-200">
            <span>Nội dung tiêu chí</span>
            <span className="text-center">SV chấm</span>
            <span className="text-center">Lớp chấm</span>
          </div>

          <div className="max-h-[620px] divide-y divide-slate-100 overflow-y-auto">
            {criteriaList.map((c, index) => {
              const key = c.criteriaCode || String(c.criteriaId)
              const max = Number(c.maxScore || 10)
              const stScore = c.studentScore != null ? Number(c.studentScore) : 0
              const clScore = scores[key] != null ? scores[key] : stScore
              const isChanged = Number(clScore) !== stScore

              return (
                <div
                  key={key || index}
                  className={`grid grid-cols-[1fr_80px_90px] items-center gap-2 px-4 py-3 transition-colors ${
                    isChanged ? "bg-amber-50/60" : "hover:bg-slate-50/60"
                  }`}
                >
                  <div className="pr-2">
                    <div className="flex items-start gap-1.5">
                      {isChanged && (
                        <span className="mt-1 size-2 rounded-full bg-amber-500 shrink-0" title="Đã sửa điểm" />
                      )}
                      <div>
                        <span className="text-sm font-medium text-slate-800 leading-snug block">
                          {c.title}
                        </span>
                        <div className="mt-1 flex flex-wrap items-center gap-2 text-xs text-slate-400">
                          <span className="font-semibold text-slate-500">Tối đa {max}đ</span>
                          {c.requiresProof && (
                            <span className="text-brand font-medium text-[11px] flex items-center gap-1">
                              <Paperclip className="size-3" /> Cần MC ({proofCountByCode[c.criteriaCode] || 0})
                            </span>
                          )}
                          {c.requiresProof && (proofCountByCode[c.criteriaCode] || 0) === 0 && stScore > 0 && (
                            <span className="inline-flex items-center gap-1 rounded bg-rose-50 border border-rose-200 px-1.5 py-0.5 text-[10px] font-semibold text-rose-700">
                              <AlertTriangle className="size-3" /> Thiếu minh chứng
                            </span>
                          )}
                        </div>
                        <input
                          type="text"
                          disabled={isSelfForm || detail.status !== "SUBMITTED"}
                          value={notes[key] || ""}
                          onChange={(e) => {
                            setNotes({ ...notes, [key]: e.target.value })
                            setIsDirty(true)
                          }}
                          placeholder="Ghi chú riêng cho tiêu chí này (tùy chọn)..."
                          className="mt-1.5 w-full rounded border border-slate-200 bg-white px-2 py-1 text-xs text-slate-700 placeholder-slate-400 focus:border-brand focus:outline-none disabled:bg-slate-50"
                        />
                      </div>
                    </div>
                  </div>

                  {/* Student self score */}
                  <div className="text-center font-mono font-semibold text-slate-700 text-sm">
                    {stScore}đ
                  </div>

                  {/* Class leader score input */}
                  <div className="flex justify-center">
                    <Input
                      type="number"
                      step="any"
                      disabled={isSelfForm || detail.status !== "SUBMITTED"}
                      onKeyDown={(e) => {
                        if (["e", "E", "+", "-"].includes(e.key)) {
                          e.preventDefault()
                        }
                      }}
                      min="0"
                      max={max}
                      value={clScore}
                      onChange={(e) => {
                        const raw = e.target.value.replace(",", ".")
                        setIsDirty(true)
                        if (raw === "") {
                          setScores({
                            ...scores,
                            [key]: "",
                          })
                        } else {
                          const parsed = parseFloat(raw)
                          const val = isNaN(parsed) ? "" : Math.min(max, Math.max(0, parsed))
                          setScores({
                            ...scores,
                            [key]: val,
                          })
                        }
                      }}
                      className="w-20 text-center font-mono font-bold text-slate-900 border-slate-300 focus:border-brand disabled:bg-slate-100 disabled:cursor-not-allowed"
                    />
                  </div>
                </div>
              )
            })}
          </div>
        </Card>

        {/* RIGHT COLUMN: PROOFS & PDF PREVIEW */}
        <div className="space-y-3">
          <div className="flex gap-2 border-b border-line pb-1">
            <button
              onClick={() => setActiveTab("proofs")}
              className={`px-4 py-2 text-xs font-bold rounded-t-lg transition-all ${
                activeTab === "proofs"
                  ? "border-b-2 border-brand text-brand bg-white"
                  : "text-muted hover:text-slate-700"
              }`}
            >
              Minh chứng ({allProofs.length})
            </button>
            <button
              onClick={() => setActiveTab("pdf")}
              className={`px-4 py-2 text-xs font-bold rounded-t-lg transition-all ${
                activeTab === "pdf"
                  ? "border-b-2 border-brand text-brand bg-white"
                  : "text-muted hover:text-slate-700"
              }`}
            >
              Bản xem trước PDF
            </button>
          </div>

          {activeTab === "proofs" ? (
            <Card className="min-h-[580px] p-4 border border-slate-200">
              <h3 className="text-xs font-bold text-slate-600 uppercase tracking-wider mb-3">
                Danh sách tài liệu minh chứng của sinh viên
              </h3>
              {allProofs.length === 0 ? (
                <div className="py-16 text-center text-muted">
                  <Paperclip className="mx-auto size-10 text-slate-300 mb-2" />
                  <p className="text-sm">Không có file minh chứng nào đính kèm cho phiếu này.</p>
                </div>
              ) : (
                <div className="space-y-3 max-h-[520px] overflow-y-auto pr-1">
                  {allProofs.map((p, idx) => (
                    <div
                      key={idx}
                      className="flex items-center justify-between p-3 rounded-lg border border-slate-200 bg-slate-50/70 hover:bg-slate-50 transition"
                    >
                      <div className="flex items-center gap-3 overflow-hidden pr-2">
                        <div className="size-8 rounded bg-brand-soft text-brand flex items-center justify-center shrink-0">
                          <FileText className="size-4" />
                        </div>
                        <div className="overflow-hidden">
                          <p className="text-xs font-bold text-slate-800 truncate" title={p.name}>
                            {p.name}
                          </p>
                          <span className="text-[11px] text-slate-500 truncate block mt-0.5">
                            {p.criteriaTitle || p.criteriaCode}
                          </span>
                        </div>
                      </div>
                      <button
                        type="button"
                        onClick={() => handleViewProof(p)}
                        className="inline-flex items-center gap-1 px-2.5 py-1 text-xs font-semibold text-brand hover:underline shrink-0 bg-white border border-slate-200 rounded-md shadow-2xs cursor-pointer"
                      >
                        <ExternalLink className="size-3" />
                        Xem
                      </button>
                    </div>
                  ))}
                </div>
              )}
            </Card>
          ) : (
            <div className="min-h-[580px]">
              <PdfViewer
                score={total}
                studentTotal={detail?.studentTotal}
                classTotal={total}
                user={{
                  fullName: detail?.studentName || "Sinh viên",
                  userCode: detail?.studentCode || "—",
                  className: detail?.className || "—",
                  majorName: detail?.majorName || "—",
                  facultyName: detail?.departmentName || "—",
                  academicCohort: detail?.academicCohort || "—",
                  dob: detail?.dob || "",
                }}
                semesterName={detail?.semesterName || "Học kỳ 1"}
                academicYear="2026 - 2027"
                details={detail?.details}
                scores={
                  detail?.details
                    ? Object.fromEntries(detail.details.map((d) => [d.criteriaCode, d.studentScore]))
                    : {}
                }
                classScores={scores}
                studentSignature={
                  detail?.studentSignature ||
                  (detail?.studentId ? localStorage.getItem(`user_signature_${detail.studentId}`) : null)
                }
                classSignature={
                  detail?.status === "CLASS_APPROVED" || detail?.status === "FACULTY_APPROVED" || detail?.status === "DEAN_APPROVED"
                    ? detail?.classSignature
                    : null
                }
                classLeaderName={
                  detail?.status === "CLASS_APPROVED" || detail?.status === "FACULTY_APPROVED" || detail?.status === "DEAN_APPROVED"
                    ? (detail?.classLeaderName || currentUser?.fullName || "Lớp trưởng")
                    : ""
                }
                deanSignature={
                  detail?.status === "DEAN_APPROVED"
                    ? detail?.deanSignature
                    : null
                }
                deanName={
                  detail?.status === "DEAN_APPROVED"
                    ? (detail?.deanName || "Trưởng Khoa CNTT")
                    : ""
                }
              />
            </div>
          )}
        </div>
      </div>

      {/* STICKY BOTTOM TOOLBAR FOR CLASS ASSESSMENT (RESPONSIVE) */}
      <div className="sticky bottom-0 z-20 mt-4 rounded-xl border border-slate-300 bg-white/95 p-3.5 sm:p-4 backdrop-blur shadow-lg">
        <div className="mb-3 flex flex-col sm:flex-row sm:items-center justify-between gap-3 sm:gap-4 border-b border-slate-100 pb-3">
          <div className="flex flex-wrap items-center gap-3 sm:gap-6 text-xs sm:text-sm">
            <span>
              Tổng SV: <b className="font-mono text-slate-800">{detail.studentTotal || 0}đ</b>
            </span>
            <span>
              Điểm Lớp: <b className="font-mono text-brand text-base sm:text-lg font-black">{total}đ</b> / 100
            </span>
            <span>
              Xếp loại:{" "}
              <b className="px-2 py-0.5 rounded-full bg-emerald-50 text-emerald-700 border border-emerald-200 text-xs font-bold">
                {rankScore(total)}
              </b>
            </span>
            {changedCount > 0 && (
              <span className="text-xs text-amber-700 bg-amber-50 border border-amber-200 px-2 py-0.5 rounded-full font-medium">
                Đã điều chỉnh {changedCount} mục
              </span>
            )}
          </div>

          <div className="flex flex-wrap items-center gap-2 w-full sm:w-auto">
            <Button
              variant="secondary"
              onClick={handleSaveClassDraft}
              loading={savingDraft}
              disabled={submitting || isSelfForm || detail.status !== "SUBMITTED"}
              className="flex-1 sm:flex-none"
            >
              <Save className="size-4" />
              Lưu nháp chấm
            </Button>
            <Button
              variant="danger"
              onClick={() => setRejectModalOpen(true)}
              disabled={submitting || isSelfForm || detail.status !== "SUBMITTED"}
              className="flex-1 sm:flex-none"
              title={isSelfForm ? "Không thể tự xử lý phiếu của chính mình (BUS-CLS02-04)" : ""}
            >
              Trả lại phiếu
            </Button>
            <Button
              variant="primary"
              onClick={handleOpenSignModal}
              loading={submitting}
              disabled={isSelfForm || detail.status !== "SUBMITTED"}
              className="flex-1 sm:flex-none bg-brand text-white"
              title={isSelfForm ? "Không thể tự xử lý phiếu của chính mình (BUS-CLS02-04)" : ""}
            >
              Ký và duyệt phiếu
            </Button>
          </div>
        </div>

        <Textarea
          label={`Nhận xét đánh giá cấp lớp (${comment.trim().length}/1000 ký tự)`}
          value={comment}
          maxLength={1000}
          disabled={isSelfForm}
          onChange={(e) => setComment(e.target.value)}
          placeholder={isSelfForm ? "Không khả dụng cho phiếu của chính mình" : "Nhập nhận xét (tối thiểu 10 ký tự) của ban cán sự lớp về phiếu rèn luyện này..."}
          error={error}
        />
      </div>

      {/* SIGN & CONFIRM MODAL */}
      <SignConfirmModal
        open={signModalOpen}
        level={2}
        userName={currentUser?.fullName || "Cán bộ lớp"}
        positionLabel={currentUser?.positionTitle || "Lớp trưởng"}
        signatureImage={classLeaderSig}
        onNavigateToSignature={() => navigate("/class-leader/signature")}
        summaryData={{
          studentName: detail.studentName,
          studentCode: detail.studentCode,
          studentClass: detail.className,
          semesterName: detail.semesterName || "Học kỳ đánh giá",
          proofCount: allProofs.length,
          totalScore: total,
          rank: rankScore(total),
        }}
        onClose={() => setSignModalOpen(false)}
        onConfirm={handleConfirmApprove}
      />

      {/* REJECT MODAL */}
      <Modal
        open={rejectModalOpen}
        title="Trả lại phiếu rèn luyện"
        onClose={() => setRejectModalOpen(false)}
        footer={
          <>
            <Button variant="secondary" onClick={() => setRejectModalOpen(false)}>
              Hủy bỏ
            </Button>
            <Button
              variant="danger"
              loading={submitting}
              onClick={handleConfirmReject}
            >
              Xác nhận trả lại
            </Button>
          </>
        }
      >
        <div className="space-y-3">
          <p className="text-xs text-slate-600">
            Phiếu sẽ được chuyển về trạng thái <b>Đã chuyển trả (REJECTED)</b>. Sinh viên{" "}
            <b>{detail.studentName}</b> sẽ nhận được thông báo kèm lý do để tiến hành sửa đổi và nộp lại.
          </p>
          <Textarea
            label={`Lý do trả lại phiếu — Bắt buộc (${rejectReasonText.trim().length}/1000 ký tự)`}
            value={rejectReasonText}
            maxLength={1000}
            onChange={(e) => setRejectReasonText(e.target.value)}
            placeholder="Ví dụ (tối thiểu 10 ký tự): Thiếu minh chứng cho tiêu chí 1.2; điểm tự chấm GPA chưa khớp bảng điểm..."
            rows={4}
          />
        </div>
      </Modal>

      {/* MODAL XÁC NHẬN THOÁT KHI CHƯA LƯU (UC-CLS-03 2a) */}
      <Modal
        open={Boolean(pendingNavPath)}
        title="Bạn có thay đổi chấm điểm chưa lưu"
        onClose={() => setPendingNavPath(null)}
        footer={
          <div className="flex justify-end gap-2">
            <Button variant="secondary" onClick={() => setPendingNavPath(null)}>
              Ở lại
            </Button>
            <Button
              variant="danger"
              onClick={() => {
                const target = pendingNavPath
                setPendingNavPath(null)
                navigate(target)
              }}
            >
              Rời khỏi không lưu
            </Button>
            <Button
              variant="primary"
              loading={savingDraft}
              onClick={async () => {
                const target = pendingNavPath
                await handleSaveClassDraft()
                setPendingNavPath(null)
                navigate(target)
              }}
            >
              Lưu nháp rồi đi
            </Button>
          </div>
        }
      >
        <p className="text-sm text-slate-600">
          Các điểm lớp chấm hoặc ghi chú tiêu chí bạn vừa thay đổi chưa được lưu. Bạn có muốn lưu nháp trước khi chuyển trang không?
        </p>
      </Modal>

      {/* MODAL LIGHTBOX XEM TÀI LIỆU MINH CHỨNG */}
      <EvidenceViewer proof={previewProof} onClose={() => setPreviewProof(null)} />
    </>
  )
}
