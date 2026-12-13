import { AlertCircle, ArrowLeft, CheckCircle2, Clock, Loader2, PenTool, ShieldCheck } from "lucide-react"
import { useEffect, useMemo, useState } from "react"
import { useNavigate, useParams } from "react-router-dom"
import { submissionService, OFFICIAL_DRL_2026_BLOCKS } from "../../services/submission-service"
import { useAuthStore } from "../../stores/useAuthStore"
import PdfViewer from "../../components/ui/PdfViewer"
import ProgressStepper from "../../components/ui/ProgressStepper"
import StatusTag from "../../components/ui/StatusTag"
import { Button, Card, PageTitle } from "../../components/ui/Primitives"

const formatTs = (val) => {
  if (!val) return "—"
  try {
    return new Date(val).toLocaleString("vi-VN", {
      day: "2-digit",
      month: "2-digit",
      year: "numeric",
      hour: "2-digit",
      minute: "2-digit",
    })
  } catch {
    return "—"
  }
}

export default function SubmissionDetailPage() {
  const { id } = useParams()
  const navigate = useNavigate()
  const user = useAuthStore((state) => state.user)

  const [form, setForm] = useState(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState("")

  useEffect(() => {
    let active = true
    const loadDetail = async () => {
      setLoading(true)
      setError("")
      try {
        let data = null
        try {
          data = await submissionService.getMyFormById(id)
        } catch {
          data = await submissionService.getMyForm(id)
        }
        if (active) setForm(data)
      } catch (err) {
        if (active) setError(err.message || "Không tìm thấy phiếu hoặc bạn không có quyền xem.")
      } finally {
        if (active) setLoading(false)
      }
    }
    if (id) loadDetail()
    return () => {
      active = false
    }
  }, [id])

  const { scoresMap, classScoresMap, detailByCode, blocks } = useMemo(() => {
    const sMap = {}
    const cMap = {}
    const dMap = {}
    ;(form?.details || []).forEach((d) => {
      if (d.criteriaCode) {
        sMap[d.criteriaCode] = d.studentScore != null ? Number(d.studentScore) : 0
        if (d.classScore != null) cMap[d.criteriaCode] = Number(d.classScore)
        dMap[d.criteriaCode] = d
      }
    })

    let parsedBlocks = OFFICIAL_DRL_2026_BLOCKS
    if (form?.templateLayoutJson) {
      try {
        const parsed =
          typeof form.templateLayoutJson === "string"
            ? JSON.parse(form.templateLayoutJson)
            : form.templateLayoutJson
        if (Array.isArray(parsed) && parsed.length > 0) parsedBlocks = parsed
        else if (Array.isArray(parsed?.blocks) && parsed.blocks.length > 0) parsedBlocks = parsed.blocks
      } catch {}
    }
    return { scoresMap: sMap, classScoresMap: cMap, detailByCode: dMap, blocks: parsedBlocks }
  }, [form])

  if (loading) {
    return (
      <Card className="flex flex-col items-center justify-center p-12 text-slate-500">
        <Loader2 className="size-8 animate-spin text-brand mb-3" />
        <p className="text-sm">Đang tải chi tiết phiếu...</p>
      </Card>
    )
  }

  if (error || !form) {
    return (
      <Card className="flex flex-col items-center justify-center p-12 text-center">
        <AlertCircle className="size-10 text-rose-500 mb-3" />
        <h3 className="text-base font-semibold text-slate-800">Không thể hiển thị phiếu</h3>
        <p className="mt-1 text-sm text-slate-500">{error}</p>
        <Button variant="secondary" className="mt-4" onClick={() => navigate(-1)}>
          <ArrowLeft className="size-4" />
          Quay lại
        </Button>
      </Card>
    )
  }

  const stepMap = {
    DRAFT: 0,
    REJECTED: 0,
    SUBMITTED: 1,
    CLASS_APPROVED: 2,
    DEAN_APPROVED: 3,
  }
  const currentStep = stepMap[form.status] ?? 0
  const isOfficial = form.status === "DEAN_APPROVED"

  const sigSlots = [
    {
      label: "Sinh viên",
      signed: form.status !== "DRAFT" && form.status !== "REJECTED" && Boolean(form.studentSignature || form.studentSignedAt),
      signer: form.studentName || user?.fullName || "—",
      time: form.studentSignedAt,
    },
    {
      label: "Cán bộ lớp",
      signed: form.status === "CLASS_APPROVED" || form.status === "DEAN_APPROVED",
      signer: form.classLeaderName || "—",
      time: form.classSignedAt,
    },
    {
      label: "Trưởng khoa",
      signed: form.status === "DEAN_APPROVED",
      signer: form.deanName || "—",
      time: form.deanSignedAt,
    },
  ]

  return (
    <>
      <PageTitle
        title="Chi tiết phiếu rèn luyện"
        description={`${form.semesterName || "Học kỳ"} — ${form.formName || "DRL-2026"}`}
        action={
          <div className="flex items-center gap-2">
            <StatusTag status={form.status} />
            <Button variant="secondary" onClick={() => navigate(-1)}>
              <ArrowLeft className="size-4" />
              Quay lại
            </Button>
          </div>
        }
      />

      <Card className="mb-4">
        <ProgressStepper current={currentStep} />
      </Card>

      <div className="grid gap-4 lg:grid-cols-2">
        <div className="space-y-4">
          <Card>
            <div className="flex items-center justify-between border-b border-line pb-3 mb-3">
              <h2 className="font-semibold text-slate-800">Nội dung đánh giá</h2>
              <div className="text-xs text-slate-600">
                Tổng SV: <b className="font-mono text-slate-900">{form.studentTotal ?? 0}đ</b>
                {form.classTotal != null && (
                  <span className="ml-3">
                    Tổng Lớp: <b className="font-mono text-brand">{form.classTotal}đ</b>
                  </span>
                )}
              </div>
            </div>
            {blocks.map((g, gi) => (
              <div key={g.id || gi} className="border-t border-line py-3 first:border-0">
                <p className="font-semibold text-sm text-slate-800">{g.title}</p>
                {(g.children || []).map((crit) => {
                  const d = detailByCode[crit.fieldCode] || {}
                  return (
                    <div key={crit.fieldCode} className="mt-2 flex items-start justify-between gap-3 text-xs text-slate-600">
                      <span className="flex-1">{crit.title}</span>
                      <span className="font-mono whitespace-nowrap">
                        <b className="text-slate-900">{d.studentScore ?? 0}</b>
                        {d.classScore != null && <span className="text-brand"> (Lớp: {d.classScore})</span>}
                        {" / "}
                        {crit.maxScore}đ
                      </span>
                    </div>
                  )
                })}
              </div>
            ))}
          </Card>

          {/* 3 ô chữ ký (DIS-STU07-03) */}
          <Card>
            <h2 className="font-semibold text-slate-800 mb-3 flex items-center gap-2">
              <PenTool className="size-4 text-brand" />
              Tiến độ 3 ô chữ ký
            </h2>
            <div className="grid gap-3 sm:grid-cols-3">
              {sigSlots.map((slot) => (
                <div
                  key={slot.label}
                  className={`rounded-xl border p-3 text-xs ${
                    slot.signed ? "border-emerald-200 bg-emerald-50/50" : "border-slate-200 bg-slate-50/60"
                  }`}
                >
                  <div className="flex items-center justify-between font-semibold text-slate-800">
                    <span>{slot.label}</span>
                    {slot.signed ? (
                      <CheckCircle2 className="size-4 text-emerald-600" />
                    ) : (
                      <Clock className="size-4 text-slate-400" />
                    )}
                  </div>
                  <p className="mt-1 font-medium text-slate-700">
                    {slot.signed ? "Đã ký" : "Chưa ký"}
                  </p>
                  {slot.signed && (
                    <>
                      <p className="text-slate-600 truncate mt-0.5">{slot.signer}</p>
                      <p className="text-[11px] text-slate-400 mt-0.5">{formatTs(slot.time)}</p>
                    </>
                  )}
                </div>
              ))}
            </div>
          </Card>

          {/* Timeline lịch sử xử lý */}
          <Card>
            <h2 className="font-semibold text-slate-800 mb-3 flex items-center gap-2">
              <ShieldCheck className="size-4 text-brand" />
              Lịch sử xử lý
            </h2>
            {!form.auditLogs || form.auditLogs.length === 0 ? (
              <p className="text-xs text-muted">Chưa có bản ghi lịch sử xử lý.</p>
            ) : (
              <div className="space-y-3">
                {form.auditLogs.map((log, idx) => (
                  <div key={idx} className="flex items-start gap-3 text-xs border-l-2 border-brand/30 pl-3">
                    <div className="flex-1">
                      <p className="font-semibold text-slate-800">
                        {log.action} ({log.fromStatus || "—"} → {log.toStatus || "—"})
                      </p>
                      <p className="text-slate-600">
                        {log.actorName} {log.note ? `— "${log.note}"` : ""}
                      </p>
                    </div>
                    <span className="text-[11px] text-slate-400 whitespace-nowrap">
                      {formatTs(log.createdAt)}
                    </span>
                  </div>
                ))}
              </div>
            )}
          </Card>
        </div>

        <div>
          <PdfViewer
            official={isOfficial}
            user={{
              fullName: form.studentName || user?.fullName,
              userCode: form.studentCode || user?.userCode,
              className: form.className || user?.className,
              majorName: form.majorName || user?.majorName,
              facultyName: form.departmentName || user?.departmentName,
              academicCohort: form.academicCohort || user?.academicCohort,
              dob: form.dob || user?.dob,
              signatureSpecimenUrl: form.studentSignature || user?.signatureSpecimenUrl,
            }}
            semesterName={form.semesterName}
            scores={scoresMap}
            classScores={classScoresMap}
            studentTotal={form.studentTotal}
            classTotal={form.classTotal}
            finalTotal={form.classTotal ?? form.studentTotal}
            studentSignature={form.studentSignature}
            classSignature={form.classSignature}
            classLeaderName={form.classLeaderName}
            deanSignature={form.deanSignature}
            deanName={form.deanName}
          />
        </div>
      </div>
    </>
  )
}
