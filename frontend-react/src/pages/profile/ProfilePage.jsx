import { useEffect, useMemo, useRef, useState } from "react"
import { useNavigate } from "react-router-dom"
import toast from "react-hot-toast"
import {
  AlertCircle,
  BellRing,
  Building2,
  Calendar,
  CheckCircle2,
  Clock,
  FileCheck2,
  FileWarning,
  GraduationCap,
  IdCard,
  Info,
  Lock,
  Mail,
  Paperclip,
  Send,
  Shield,
  ShieldAlert,
  Signature,
  Upload,
  User as UserIcon,
  XCircle,
} from "lucide-react"
import { useAuthStore } from "../../stores/useAuthStore"
import { authService } from "../../services/auth-service"
import { profileService } from "../../services/profile-service"
import { homeByRole } from "../../common/permission-config"
import {
  Button,
  CancelButton,
  Card,
  ConfirmButton,
  Modal,
  PageTitle,
} from "../../components/ui/Primitives"

const ROLE_LABEL_MAP = {
  admin: "Quản trị viên hệ thống (ADMIN)",
  student: "Sinh viên",
  "class-leader": "Cán bộ lớp (Lớp trưởng)",
  "class-deputy": "Cán bộ lớp (Lớp phó)",
  dean: "Ban Chủ nhiệm Khoa (Trưởng/Phó Khoa)",
}

const CORRECTION_FIELD_OPTIONS = [
  { key: "userCode", label: "Mã SV / Mã CB" },
  { key: "fullName", label: "Họ và tên" },
  { key: "dob", label: "Ngày sinh" },
  { key: "department", label: "Đơn vị / Khoa" },
  { key: "major", label: "Ngành đào tạo" },
  { key: "classEntity", label: "Lớp sinh hoạt" },
  { key: "academicCohort", label: "Khóa học" },
  { key: "email", label: "Email công vụ" },
]

export default function ProfilePage() {
  const user = useAuthStore((state) => state.user)
  const checkAuth = useAuthStore((state) => state.checkAuth)
  const navigate = useNavigate()

  const isSetupMode = user?.profileCompleted === false
  const isStudentOrClassRole = ["student", "class-leader", "class-deputy"].includes(user?.role)
  const isSignerRole = ["student", "class-leader", "class-deputy", "dean"].includes(user?.role)

  // Catalog options for setup mode
  const [options, setOptions] = useState({ departments: [], majors: [], classes: [] })
  const [setupForm, setSetupForm] = useState({
    userCode: "",
    fullName: "",
    dob: "",
    departmentId: "",
    majorId: "",
    classId: "",
    academicCohort: "",
  })
  const [setupErrors, setSetupErrors] = useState({})
  const [savingSetup, setSavingSetup] = useState(false)

  // Signature upload (BUS-AUTH05-03)
  const sigInputRef = useRef(null)
  const [uploadingSig, setUploadingSig] = useState(false)
  const [pendingSigDataUrl, setPendingSigDataUrl] = useState("")

  // Report discrepancy modal (1b-4b)
  const [reportModalOpen, setReportModalOpen] = useState(false)
  const [reportForm, setReportForm] = useState({
    fieldName: "fullName",
    requestedValue: "",
    reason: "",
    proofUrl: "",
    proofFileName: "",
  })
  const [reportError, setReportError] = useState("")
  const [uploadingProof, setUploadingProof] = useState(false)
  const [submittingReport, setSubmittingReport] = useState(false)
  const [correctionRequests, setCorrectionRequests] = useState([])
  const [loadingRequests, setLoadingRequests] = useState(false)

  // Email notification preferences (Brevo)
  const [reminders, setReminders] = useState(true)
  const [classUpdates, setClassUpdates] = useState(true)
  const [savingPrefs, setSavingPrefs] = useState(false)

  useEffect(() => {
    if (!user) return
    setSetupForm({
      userCode: user.userCode || user.userID || "",
      fullName: user.fullName || user.name || "",
      dob: user.dob || "",
      departmentId: user.departmentId ? String(user.departmentId) : "",
      majorId: user.majorId ? String(user.majorId) : "",
      classId: user.classId ? String(user.classId) : "",
      academicCohort: user.academicCohort || "",
    })
    setReminders(user.emailRemindersEnabled !== false)
    setClassUpdates(user.emailClassUpdatesEnabled !== false)
  }, [user])

  useEffect(() => {
    if (isSetupMode) {
      profileService
        .getOptions()
        .then((data) => {
          setOptions({
            departments: data?.departments || [],
            majors: data?.majors || [],
            classes: data?.classes || [],
          })
        })
        .catch(() => {})
    }
  }, [isSetupMode])

  const loadCorrectionRequests = async () => {
    setLoadingRequests(true)
    try {
      const list = await profileService.getMyCorrectionRequests()
      setCorrectionRequests(Array.isArray(list) ? list : [])
    } catch {
      setCorrectionRequests([])
    } finally {
      setLoadingRequests(false)
    }
  }

  useEffect(() => {
    if (!isSetupMode) {
      loadCorrectionRequests()
    }
  }, [isSetupMode])

  const filteredMajors = useMemo(() => {
    if (!setupForm.departmentId) return options.majors
    return options.majors.filter((m) => String(m.departmentId) === String(setupForm.departmentId))
  }, [options.majors, setupForm.departmentId])

  const filteredClasses = useMemo(() => {
    return options.classes.filter((c) => {
      if (setupForm.departmentId && String(c.departmentId) !== String(setupForm.departmentId)) {
        return false
      }
      if (setupForm.majorId && c.majorId && String(c.majorId) !== String(setupForm.majorId)) {
        return false
      }
      return true
    })
  }, [options.classes, setupForm.departmentId, setupForm.majorId])

  const getCurrentFieldValue = (fieldKey) => {
    if (!user) return ""
    switch (fieldKey) {
      case "userCode":
        return user.userCode || user.userID || ""
      case "fullName":
        return user.fullName || user.name || ""
      case "dob":
        return user.dob || ""
      case "department":
        return user.departmentName || user.facultyName || ""
      case "major":
        return user.majorName || ""
      case "classEntity":
        return user.className || ""
      case "academicCohort":
        return user.academicCohort || ""
      case "email":
        return user.email || ""
      default:
        return ""
    }
  }

  const handleSignatureFileChange = async (e) => {
    const file = e.target.files?.[0]
    e.target.value = ""
    if (!file) return

    const lower = file.name.toLowerCase()
    if (!(lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg"))) {
      toast.error("Ảnh chữ ký chỉ chấp nhận định dạng .png hoặc .jpg (BUS-AUTH05-03)")
      return
    }
    if (file.size > 2 * 1024 * 1024) {
      toast.error("Dung lượng ảnh chữ ký tối đa 2 MB")
      return
    }

    if (isSetupMode) {
      const reader = new FileReader()
      reader.onload = () => setPendingSigDataUrl(String(reader.result || ""))
      reader.readAsDataURL(file)
      toast.success("Đã chọn ảnh chữ ký. Nhấn 'Lưu & Hoàn tất thiết lập' để lưu lên MinIO.")
      return
    }

    setUploadingSig(true)
    try {
      await profileService.uploadSignature(file)
      await checkAuth()
      toast.success("Đã mã hóa và lưu ảnh chữ ký lên hạ tầng MinIO!")
    } catch (err) {
      toast.error(err.message || "Không thể tải lên ảnh chữ ký")
    } finally {
      setUploadingSig(false)
    }
  }

  const handleCompleteProfile = async (e) => {
    e.preventDefault()
    const errs = {}
    if (!setupForm.fullName.trim()) errs.fullName = "Vui lòng nhập Họ và tên"
    if (!setupForm.userCode.trim()) errs.userCode = "Vui lòng nhập Mã SV / Mã CB"
    if (!setupForm.dob) errs.dob = "Vui lòng chọn Ngày sinh"
    if ((isStudentOrClassRole || user?.role === "dean") && !setupForm.departmentId) {
      errs.departmentId = "Vui lòng chọn Khoa / Đơn vị"
    }
    if (isStudentOrClassRole && !setupForm.classId) {
      errs.classId = "Vui lòng chọn Lớp sinh hoạt"
    }

    if (Object.keys(errs).length > 0) {
      setSetupErrors(errs)
      return
    }

    setSavingSetup(true)
    setSetupErrors({})
    try {
      await profileService.completeProfile({
        fullName: setupForm.fullName.trim(),
        userCode: setupForm.userCode.trim(),
        dob: setupForm.dob,
        departmentId: setupForm.departmentId ? Number(setupForm.departmentId) : null,
        majorId: setupForm.majorId ? Number(setupForm.majorId) : null,
        classId: setupForm.classId ? Number(setupForm.classId) : null,
        academicCohort: setupForm.academicCohort?.trim() || null,
        signatureImage: pendingSigDataUrl || null,
      })
      const updated = await checkAuth()
      toast.success("Hoàn tất thiết lập hồ sơ cá nhân! Đã mở khóa thanh điều hướng.")
      navigate(homeByRole[updated?.role || user?.role] || "/student/dashboard", { replace: true })
    } catch (err) {
      toast.error(err.message || "Lỗi lưu thông tin hồ sơ")
    } finally {
      setSavingSetup(false)
    }
  }

  const handleOpenReportModal = () => {
    setReportForm({
      fieldName: "fullName",
      requestedValue: "",
      reason: "",
      proofUrl: "",
      proofFileName: "",
    })
    setReportError("")
    setReportModalOpen(true)
  }

  const handleProofUpload = async (e) => {
    const file = e.target.files?.[0]
    e.target.value = ""
    if (!file) return
    setUploadingProof(true)
    setReportError("")
    try {
      const res = await profileService.uploadCorrectionProof(file)
      setReportForm((prev) => ({
        ...prev,
        proofUrl: res?.proofUrl || "",
        proofFileName: res?.proofFileName || file.name,
      }))
      toast.success("Đã đính kèm minh chứng!")
    } catch (err) {
      setReportError(err.message || "Lỗi tải lên minh chứng")
    } finally {
      setUploadingProof(false)
    }
  }

  const handleSubmitReport = async (e) => {
    e.preventDefault()
    setReportError("")
    if (!reportForm.requestedValue.trim()) {
      setReportError("Vui lòng nhập giá trị đề nghị điều chỉnh")
      return
    }
    if (!reportForm.reason.trim() || reportForm.reason.trim().length < 5) {
      setReportError("Vui lòng nhập lý do điều chỉnh (tối thiểu 5 ký tự)")
      return
    }

    const fieldMeta = CORRECTION_FIELD_OPTIONS.find((f) => f.key === reportForm.fieldName)
    setSubmittingReport(true)
    try {
      await profileService.submitCorrectionRequest({
        fieldName: reportForm.fieldName,
        fieldLabel: fieldMeta?.label || reportForm.fieldName,
        currentValue: getCurrentFieldValue(reportForm.fieldName),
        requestedValue: reportForm.requestedValue.trim(),
        reason: reportForm.reason.trim(),
        proofUrl: reportForm.proofUrl || null,
        proofFileName: reportForm.proofFileName || null,
      })
      toast.success("Đã gửi yêu cầu điều chỉnh thông tin tới Quản trị viên!")
      setReportModalOpen(false)
      loadCorrectionRequests()
    } catch (err) {
      setReportError(err.message || "Không thể gửi yêu cầu điều chỉnh")
    } finally {
      setSubmittingReport(false)
    }
  }

  const handleSavePreferences = async () => {
    setSavingPrefs(true)
    try {
      await authService.updateNotificationPreferences({
        emailRemindersEnabled: reminders,
        emailClassUpdatesEnabled: classUpdates,
      })
      useAuthStore.setState((state) => ({
        user: {
          ...state.user,
          emailRemindersEnabled: reminders,
          emailClassUpdatesEnabled: classUpdates,
        },
      }))
      toast.success("Đã cập nhật tùy chọn nhận thông báo email!")
    } catch (err) {
      toast.error(err.message || "Lỗi lưu cài đặt thông báo")
    } finally {
      setSavingPrefs(false)
    }
  }

  if (!user) return null

  const unitSummary = [user.departmentName || user.facultyName, user.majorName, user.className]
    .filter(Boolean)
    .join(" / ")

  const formatDateDisplay = (dateStr) => {
    if (!dateStr) return ""
    const [y, m, d] = String(dateStr).split("-")
    return y && m && d ? `${d}/${m}/${y}` : dateStr
  }

  return (
    <div className={isSetupMode ? "mx-auto max-w-3xl py-6 px-4 space-y-5" : "space-y-6"}>
      <PageTitle
        title={isSetupMode ? "Bổ sung Thông tin Hồ sơ Cá nhân" : "Hồ sơ cá nhân"}
        description={
          isSetupMode
            ? "Vui lòng hoàn thiện đầy đủ thông tin hành chính bắt buộc để mở khóa các chức năng hệ thống."
            : "Chi tiết hồ sơ cá nhân, lý lịch hành chính và ảnh chữ ký số trên hệ thống E-Form VJU."
        }
        action={
          !isSetupMode && (
            <Button
              variant="secondary"
              onClick={handleOpenReportModal}
              className="h-10 px-4 border-amber-300 bg-amber-50 text-amber-900 hover:bg-amber-100"
            >
              <FileWarning className="size-4 text-amber-700" />
              <span>Báo sai sót thông tin</span>
            </Button>
          )
        }
      />

      {/* Banner trạng thái theo UC-AUTH-05 */}
      {isSetupMode ? (
        <div className="rounded-xl border border-amber-300 bg-amber-50 p-4 flex items-start gap-3 text-sm text-amber-900">
          <ShieldAlert className="size-5 text-amber-600 shrink-0 mt-0.5" />
          <div className="space-y-1">
            <div className="font-semibold">
              Bắt buộc hoàn thiện hồ sơ lần đầu đăng nhập
            </div>
            <p className="text-xs text-amber-800 leading-relaxed">
              Hệ thống phát hiện hồ sơ của bạn còn thiếu một số thông tin hành chính bắt buộc. Toàn bộ thanh điều hướng tạm thời bị khóa cho đến khi bạn lưu và hoàn tất thiết lập bên dưới.
            </p>
          </div>
        </div>
      ) : (
        <div className="rounded-xl border border-blue-200 bg-blue-50/80 p-4 flex items-start gap-3 text-sm text-blue-950">
          <Info className="size-5 text-blue-600 shrink-0 mt-0.5" />
          <div className="space-y-1">
            <p className="text-xs sm:text-sm font-medium leading-relaxed">
              Thông tin cá nhân được đồng bộ từ Cơ sở dữ liệu nhà trường và ở chế độ Chỉ đọc. Nếu có sai sót, vui lòng liên hệ Phòng CTSV / Quản trị viên để xin điều chỉnh.
            </p>
          </div>
        </div>
      )}

      {/* Thẻ thông tin hồ sơ cá nhân (AUTH-SCR-05) */}
      <Card>
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4 pb-5 mb-5 border-b border-line">
          <div className="flex items-center gap-3.5">
            <div className="size-14 rounded-full bg-brand text-white flex items-center justify-center text-lg font-bold shadow-xs shrink-0">
              {(user.fullName || user.name || "U").charAt(0).toUpperCase()}
            </div>
            <div className="min-w-0">
              <div className="flex items-center gap-2 flex-wrap">
                <h2 className="text-base font-bold text-ink truncate">
                  {user.fullName || user.name || "Chưa cập nhật họ tên"}
                </h2>
                <span className="inline-flex items-center gap-1 rounded-full bg-slate-100 px-2.5 py-0.5 text-[11px] font-semibold text-slate-700 border border-slate-200">
                  {ROLE_LABEL_MAP[user.role] || user.role}
                </span>
              </div>
              <p className="text-xs text-muted font-mono mt-0.5">{user.email}</p>
            </div>
          </div>

          {!isSetupMode && (
            <span className="inline-flex items-center gap-1.5 rounded-lg border border-slate-200 bg-slate-50 px-3 py-1.5 text-xs font-medium text-slate-600 self-start sm:self-center">
              <Lock className="size-3.5 text-slate-500" />
              <span>Chế độ Chỉ đọc (Read-only)</span>
            </span>
          )}
        </div>

        {isSetupMode ? (
          /* FORM BỔ SUNG THÔNG TIN LẦN ĐẦU (LUỒNG CHÍNH 1-6) */
          <form onSubmit={handleCompleteProfile} className="space-y-4">
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
              <div>
                <label className="block text-xs font-medium text-slate-700 mb-1">
                  Mã SV / Mã CB <span className="text-brand">*</span>
                </label>
                <input
                  type="text"
                  value={setupForm.userCode}
                  disabled={Boolean(user.userCode && !user.missingProfileFields?.includes("userCode"))}
                  onChange={(e) => setSetupForm({ ...setupForm, userCode: e.target.value })}
                  placeholder="VD: 23BCSE001"
                  className="h-10 w-full rounded-lg border border-line bg-white px-3 text-sm font-mono outline-none focus:border-brand focus:ring-2 focus:ring-brand-soft disabled:bg-slate-100 disabled:text-slate-500"
                />
                {setupErrors.userCode && (
                  <span className="block mt-1 text-xs text-brand">{setupErrors.userCode}</span>
                )}
              </div>

              <div>
                <label className="block text-xs font-medium text-slate-700 mb-1">
                  Họ và tên <span className="text-brand">*</span>
                </label>
                <input
                  type="text"
                  value={setupForm.fullName}
                  disabled={Boolean(user.fullName && !user.missingProfileFields?.includes("fullName"))}
                  onChange={(e) => setSetupForm({ ...setupForm, fullName: e.target.value })}
                  placeholder="Nhập họ và tên đầy đủ"
                  className="h-10 w-full rounded-lg border border-line bg-white px-3 text-sm outline-none focus:border-brand focus:ring-2 focus:ring-brand-soft disabled:bg-slate-100 disabled:text-slate-500"
                />
                {setupErrors.fullName && (
                  <span className="block mt-1 text-xs text-brand">{setupErrors.fullName}</span>
                )}
              </div>

              <div>
                <label className="block text-xs font-medium text-slate-700 mb-1">
                  Email công vụ
                </label>
                <input
                  type="email"
                  value={user.email || ""}
                  disabled
                  className="h-10 w-full rounded-lg border border-line bg-slate-100 px-3 text-sm text-slate-500 cursor-not-allowed"
                />
              </div>

              <div>
                <label className="block text-xs font-medium text-slate-700 mb-1">
                  Ngày sinh <span className="text-brand">*</span>
                </label>
                <input
                  type="date"
                  value={setupForm.dob}
                  onChange={(e) => setSetupForm({ ...setupForm, dob: e.target.value })}
                  className="h-10 w-full rounded-lg border border-line bg-white px-3 text-sm outline-none focus:border-brand focus:ring-2 focus:ring-brand-soft"
                />
                {setupErrors.dob && (
                  <span className="block mt-1 text-xs text-brand">{setupErrors.dob}</span>
                )}
              </div>

              {(isStudentOrClassRole || user.role === "dean") && (
                <div>
                  <label className="block text-xs font-medium text-slate-700 mb-1">
                    Khoa / Đơn vị <span className="text-brand">*</span>
                  </label>
                  <select
                    value={setupForm.departmentId}
                    onChange={(e) =>
                      setSetupForm({
                        ...setupForm,
                        departmentId: e.target.value,
                        majorId: "",
                        classId: "",
                      })
                    }
                    className="h-10 w-full rounded-lg border border-line bg-white px-3 text-sm outline-none focus:border-brand focus:ring-2 focus:ring-brand-soft"
                  >
                    <option value="">-- Chọn Khoa / Đơn vị --</option>
                    {options.departments.map((d) => (
                      <option key={d.id} value={d.id}>
                        {d.deptName} ({d.deptCode})
                      </option>
                    ))}
                  </select>
                  {setupErrors.departmentId && (
                    <span className="block mt-1 text-xs text-brand">{setupErrors.departmentId}</span>
                  )}
                </div>
              )}

              {isStudentOrClassRole && (
                <>
                  <div>
                    <label className="block text-xs font-medium text-slate-700 mb-1">
                      Ngành đào tạo
                    </label>
                    <select
                      value={setupForm.majorId}
                      onChange={(e) =>
                        setSetupForm({ ...setupForm, majorId: e.target.value, classId: "" })
                      }
                      className="h-10 w-full rounded-lg border border-line bg-white px-3 text-sm outline-none focus:border-brand focus:ring-2 focus:ring-brand-soft"
                    >
                      <option value="">-- Chọn Ngành --</option>
                      {filteredMajors.map((m) => (
                        <option key={m.id} value={m.id}>
                          {m.majorName} ({m.majorCode})
                        </option>
                      ))}
                    </select>
                  </div>

                  <div>
                    <label className="block text-xs font-medium text-slate-700 mb-1">
                      Lớp sinh hoạt <span className="text-brand">*</span>
                    </label>
                    <select
                      value={setupForm.classId}
                      onChange={(e) => {
                        const cid = e.target.value
                        const cls = options.classes.find((c) => String(c.id) === String(cid))
                        setSetupForm({
                          ...setupForm,
                          classId: cid,
                          departmentId: cls?.departmentId ? String(cls.departmentId) : setupForm.departmentId,
                          majorId: cls?.majorId ? String(cls.majorId) : setupForm.majorId,
                          academicCohort: cls?.academicCohort || setupForm.academicCohort,
                        })
                      }}
                      className="h-10 w-full rounded-lg border border-line bg-white px-3 text-sm outline-none focus:border-brand focus:ring-2 focus:ring-brand-soft"
                    >
                      <option value="">-- Chọn Lớp sinh hoạt --</option>
                      {filteredClasses.map((c) => (
                        <option key={c.id} value={c.id}>
                          {c.className} ({c.classCode})
                        </option>
                      ))}
                    </select>
                    {setupErrors.classId && (
                      <span className="block mt-1 text-xs text-brand">{setupErrors.classId}</span>
                    )}
                  </div>

                  <div>
                    <label className="block text-xs font-medium text-slate-700 mb-1">
                      Khóa học
                    </label>
                    <input
                      type="text"
                      value={setupForm.academicCohort}
                      onChange={(e) => setSetupForm({ ...setupForm, academicCohort: e.target.value })}
                      placeholder="VD: K23"
                      className="h-10 w-full rounded-lg border border-line bg-white px-3 text-sm outline-none focus:border-brand focus:ring-2 focus:ring-brand-soft"
                    />
                  </div>
                </>
              )}
            </div>

            {isSignerRole && (
              <div className="rounded-xl border border-line bg-slate-50/70 p-4 space-y-2.5">
                <div className="flex items-center justify-between gap-2">
                  <div className="flex items-center gap-2 text-xs font-semibold text-slate-800">
                    <Signature className="size-4 text-brand" />
                    <span>Ảnh chữ ký tay cá nhân (.png / .jpg) — Tùy chọn</span>
                  </div>
                  <Button
                    type="button"
                    variant="secondary"
                    onClick={() => sigInputRef.current?.click()}
                    className="h-9 text-xs"
                  >
                    <Upload className="size-3.5" />
                    <span>Chọn ảnh chữ ký</span>
                  </Button>
                </div>
                {(pendingSigDataUrl || user.signatureSpecimenUrl) && (
                  <div className="p-2.5 rounded-lg bg-white border border-line inline-block">
                    <img
                      src={pendingSigDataUrl || user.signatureSpecimenUrl}
                      alt="Ảnh chữ ký"
                      className="h-16 object-contain"
                    />
                  </div>
                )}
              </div>
            )}

            <div className="flex justify-end pt-2">
              <Button
                type="submit"
                variant="primary"
                loading={savingSetup}
                className="h-10 px-5"
              >
                <CheckCircle2 className="size-4" />
                <span>Lưu & Hoàn tất thiết lập</span>
              </Button>
            </div>
          </form>
        ) : (
          /* CHẾ ĐỘ XEM CHI TIẾT HỒ SƠ CÁ NHÂN READ-ONLY (LUỒNG THAY THẾ 1a-4a, BẢNG 2-10) */
          <div className="space-y-6">
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
              <div>
                <label className="flex items-center gap-1.5 text-xs font-medium text-muted mb-1">
                  <IdCard className="size-3.5" />
                  <span>Mã SV / Mã CB</span>
                </label>
                <input
                  type="text"
                  value={user.userCode || user.userID || "—"}
                  disabled
                  readOnly
                  className="h-10 w-full rounded-lg border border-line bg-slate-100 px-3 text-sm font-mono font-semibold text-slate-700 cursor-not-allowed"
                />
              </div>

              <div>
                <label className="flex items-center gap-1.5 text-xs font-medium text-muted mb-1">
                  <UserIcon className="size-3.5" />
                  <span>Họ và tên</span>
                </label>
                <input
                  type="text"
                  value={user.fullName || user.name || "—"}
                  disabled
                  readOnly
                  className="h-10 w-full rounded-lg border border-line bg-slate-100 px-3 text-sm font-medium text-slate-700 cursor-not-allowed"
                />
              </div>

              <div className="sm:col-span-2">
                <label className="flex items-center gap-1.5 text-xs font-medium text-muted mb-1">
                  <Building2 className="size-3.5" />
                  <span>Đơn vị / Khoa / Lớp</span>
                </label>
                <input
                  type="text"
                  value={unitSummary || "—"}
                  disabled
                  readOnly
                  className="h-10 w-full rounded-lg border border-line bg-slate-100 px-3 text-sm text-slate-700 cursor-not-allowed"
                />
              </div>

              <div>
                <label className="flex items-center gap-1.5 text-xs font-medium text-muted mb-1">
                  <Mail className="size-3.5" />
                  <span>Email công vụ</span>
                </label>
                <input
                  type="email"
                  value={user.email || "—"}
                  disabled
                  readOnly
                  className="h-10 w-full rounded-lg border border-line bg-slate-100 px-3 text-sm font-mono text-slate-700 cursor-not-allowed"
                />
              </div>

              <div>
                <label className="flex items-center gap-1.5 text-xs font-medium text-muted mb-1">
                  <Calendar className="size-3.5" />
                  <span>Ngày sinh</span>
                </label>
                <input
                  type="text"
                  value={formatDateDisplay(user.dob) || "Chưa cập nhật"}
                  disabled
                  readOnly
                  className="h-10 w-full rounded-lg border border-line bg-slate-100 px-3 text-sm text-slate-700 cursor-not-allowed"
                />
              </div>

              {user.academicCohort && (
                <div>
                  <label className="flex items-center gap-1.5 text-xs font-medium text-muted mb-1">
                    <GraduationCap className="size-3.5" />
                    <span>Khóa học</span>
                  </label>
                  <input
                    type="text"
                    value={user.academicCohort}
                    disabled
                    readOnly
                    className="h-10 w-full rounded-lg border border-line bg-slate-100 px-3 text-sm text-slate-700 cursor-not-allowed"
                  />
                </div>
              )}
            </div>

            {/* Ảnh chữ ký tay (Bảng 2-10 #6, BUS-AUTH05-03) */}
            <div className="rounded-xl border border-line bg-slate-50/60 p-4 space-y-3">
              <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-2">
                <div>
                  <div className="flex items-center gap-2 text-sm font-semibold text-ink">
                    <Signature className="size-4 text-brand" />
                    <span>Ảnh chữ ký tay cá nhân</span>
                  </div>
                  <p className="text-xs text-muted mt-0.5">
                    Định dạng chuẩn .png hoặc .jpg (tối đa 2 MB), lưu mã hóa trên hạ tầng MinIO cho luồng Ký số Vùng 1 & Vùng 2.
                  </p>
                </div>
                {isSignerRole && (
                  <Button
                    type="button"
                    variant="secondary"
                    loading={uploadingSig}
                    onClick={() => sigInputRef.current?.click()}
                    className="h-9 text-xs shrink-0"
                  >
                    <Upload className="size-3.5" />
                    <span>{user.signatureSpecimenUrl ? "Tải lại ảnh chữ ký" : "Tải lên ảnh chữ ký"}</span>
                  </Button>
                )}
              </div>

              {user.signatureSpecimenUrl ? (
                <div className="flex flex-col sm:flex-row sm:items-center gap-4 rounded-lg border border-line bg-white p-3">
                  <img
                    src={user.signatureSpecimenUrl}
                    alt="Ảnh chữ ký cá nhân"
                    className="h-20 max-w-[240px] object-contain border border-dashed border-slate-200 rounded p-1.5 bg-slate-50/40"
                  />
                  <div className="text-xs space-y-1 text-slate-600 min-w-0">
                    <div className="inline-flex items-center gap-1.5 text-emerald-700 font-semibold">
                      <CheckCircle2 className="size-3.5" />
                      <span>Đã đăng ký & mã hóa lưu trữ trên MinIO</span>
                    </div>
                    {user.signatureHash && (
                      <div className="font-mono text-[11px] text-slate-500 break-all">
                        SHA-256: {user.signatureHash}
                      </div>
                    )}
                  </div>
                </div>
              ) : (
                <div className="rounded-lg border border-dashed border-slate-300 bg-white px-4 py-5 text-center text-xs text-slate-500">
                  Chưa có ảnh chữ ký tay cá nhân.
                </div>
              )}
            </div>
          </div>
        )}

        <input
          ref={sigInputRef}
          type="file"
          accept=".png,.jpg,.jpeg,image/png,image/jpeg"
          onChange={handleSignatureFileChange}
          className="hidden"
        />
      </Card>

      {/* Lịch sử yêu cầu điều chỉnh thông tin (1b-4b) */}
      {!isSetupMode && (
        <Card>
          <div className="flex items-center justify-between gap-2 mb-3">
            <div className="flex items-center gap-2">
              <FileCheck2 className="size-4 text-brand" />
              <h3 className="text-sm font-semibold text-ink">
                Lịch sử yêu cầu báo sai sót thông tin
              </h3>
            </div>
            <Button variant="secondary" onClick={handleOpenReportModal} className="h-9 text-xs">
              <FileWarning className="size-3.5 text-amber-600" />
              <span>Tạo yêu cầu mới</span>
            </Button>
          </div>

          {loadingRequests ? (
            <div className="py-6 text-center text-xs text-muted">Đang tải danh sách yêu cầu...</div>
          ) : correctionRequests.length === 0 ? (
            <div className="py-6 text-center text-xs text-slate-500 border border-dashed border-line rounded-lg">
              Chưa có yêu cầu điều chỉnh thông tin nào.
            </div>
          ) : (
            <div className="divide-y divide-line rounded-lg border border-line overflow-hidden">
              {correctionRequests.map((req) => (
                <div key={req.id} className="p-3.5 text-xs bg-white hover:bg-slate-50/60 space-y-1.5">
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <div className="font-semibold text-ink">
                      Trường: <span className="text-brand">{req.fieldLabel || req.fieldName}</span>
                    </div>
                    <div className="flex items-center gap-2">
                      {req.status === "APPROVED" ? (
                        <span className="inline-flex items-center gap-1 rounded-full bg-emerald-50 px-2 py-0.5 text-[11px] font-semibold text-emerald-700 border border-emerald-200">
                          <CheckCircle2 className="size-3" /> Đã phê duyệt
                        </span>
                      ) : req.status === "REJECTED" ? (
                        <span className="inline-flex items-center gap-1 rounded-full bg-rose-50 px-2 py-0.5 text-[11px] font-semibold text-rose-700 border border-rose-200">
                          <XCircle className="size-3" /> Từ chối
                        </span>
                      ) : (
                        <span className="inline-flex items-center gap-1 rounded-full bg-amber-50 px-2 py-0.5 text-[11px] font-semibold text-amber-700 border border-amber-200">
                          <Clock className="size-3" /> Chờ Quản trị viên xử lý
                        </span>
                      )}
                      <span className="text-[11px] text-muted">
                        {req.createdAt ? new Date(req.createdAt).toLocaleString("vi-VN") : ""}
                      </span>
                    </div>
                  </div>
                  <div className="text-slate-600">
                    Giá trị cũ: <span className="font-mono">{req.currentValue || "—"}</span> → Đề nghị sửa:{" "}
                    <span className="font-mono font-semibold text-ink">{req.requestedValue}</span>
                  </div>
                  <div className="text-slate-600">Lý do: {req.reason}</div>
                  {req.proofFileName && (
                    <div className="text-[11px] text-slate-500 inline-flex items-center gap-1">
                      <Paperclip className="size-3" /> Minh chứng: {req.proofFileName}
                    </div>
                  )}
                  {req.adminNote && (
                    <div className="rounded bg-slate-50 border border-line px-2.5 py-1.5 text-[11px] text-slate-700">
                      <strong>Phản hồi Quản trị viên:</strong> {req.adminNote}
                    </div>
                  )}
                </div>
              ))}
            </div>
          )}
        </Card>
      )}

      {/* Cài đặt nhận thông báo Email (Brevo) */}
      {!isSetupMode && (
        <Card>
          <div className="flex items-center justify-between gap-2 mb-4">
            <div className="flex items-center gap-2">
              <BellRing className="size-4 text-brand" />
              <h3 className="text-sm font-semibold text-ink">Cài đặt nhận thông báo qua Email (Brevo)</h3>
            </div>
            <Button
              variant="primary"
              onClick={handleSavePreferences}
              loading={savingPrefs}
              className="h-9 px-3.5 text-xs"
            >
              Lưu cài đặt thông báo
            </Button>
          </div>

          <div className="space-y-3">
            <label className="flex items-start justify-between gap-4 p-3.5 rounded-xl border border-line bg-white hover:bg-slate-50/50 cursor-pointer transition select-none">
              <div>
                <div className="font-semibold text-ink text-xs sm:text-sm">
                  Nhận email nhắc nhở hạn chót
                </div>
                <p className="text-muted text-xs mt-0.5">
                  Gửi email nhắc nhở khi sắp đến hạn nộp phiếu tự đánh giá, hoặc trước thời điểm khóa thẩm định cấp lớp và cấp khoa.
                </p>
              </div>
              <input
                type="checkbox"
                checked={reminders}
                onChange={(e) => setReminders(e.target.checked)}
                className="size-5 rounded border-slate-300 text-brand focus:ring-brand shrink-0 cursor-pointer mt-0.5"
              />
            </label>

            <label className="flex items-start justify-between gap-4 p-3.5 rounded-xl border border-line bg-white hover:bg-slate-50/50 cursor-pointer transition select-none">
              <div>
                <div className="font-semibold text-ink text-xs sm:text-sm">
                  Nhận email cập nhật tiến độ thẩm định
                </div>
                <p className="text-muted text-xs mt-0.5">
                  Nhận thông báo khi phiếu bị trả lại hoặc các cập nhật tiến độ phê duyệt quan trọng.
                </p>
              </div>
              <input
                type="checkbox"
                checked={classUpdates}
                onChange={(e) => setClassUpdates(e.target.checked)}
                className="size-5 rounded border-slate-300 text-brand focus:ring-brand shrink-0 cursor-pointer mt-0.5"
              />
            </label>

            <div className="rounded-xl border border-amber-200 bg-amber-50/80 p-3 text-xs text-amber-900 flex items-start gap-2.5">
              <Shield className="size-4 text-amber-600 shrink-0 mt-0.5" />
              <p className="text-[11px] sm:text-xs text-amber-800">
                <b>Chính sách an toàn thông tin bắt buộc:</b> Các email về bảo mật tài khoản và công bố kết quả PDF chính thức DocMDP không thể tắt để đảm bảo giá trị pháp lý.
              </p>
            </div>
          </div>
        </Card>
      )}

      {/* Modal Báo sai sót thông tin (Luồng thay thế 1b-4b) */}
      <Modal
        open={reportModalOpen}
        onClose={() => setReportModalOpen(false)}
        title="Báo sai sót thông tin hồ sơ cá nhân"
        size="md"
        footer={
          <>
            <CancelButton onClick={() => setReportModalOpen(false)}>Hủy</CancelButton>
            <ConfirmButton loading={submittingReport} onClick={handleSubmitReport}>
              <Send className="size-4" />
              <span>Gửi yêu cầu</span>
            </ConfirmButton>
          </>
        }
      >
        <form onSubmit={handleSubmitReport} className="space-y-4">
          {reportError && (
            <div className="p-3 rounded-lg bg-rose-50 border border-rose-200 text-xs font-medium text-rose-700 flex items-center gap-2">
              <AlertCircle className="size-4 shrink-0 text-rose-600" />
              <span>{reportError}</span>
            </div>
          )}

          <div>
            <label className="block text-xs font-medium text-slate-700 mb-1">
              Trường thông tin bị sai <span className="text-brand">*</span>
            </label>
            <select
              value={reportForm.fieldName}
              onChange={(e) => setReportForm({ ...reportForm, fieldName: e.target.value })}
              className="h-10 w-full rounded-lg border border-line bg-white px-3 text-sm outline-none focus:border-brand"
            >
              {CORRECTION_FIELD_OPTIONS.map((opt) => (
                <option key={opt.key} value={opt.key}>
                  {opt.label}
                </option>
              ))}
            </select>
          </div>

          <div>
            <label className="block text-xs font-medium text-slate-700 mb-1">
              Giá trị hiện tại trên hệ thống
            </label>
            <input
              type="text"
              value={getCurrentFieldValue(reportForm.fieldName) || "Chưa có dữ liệu"}
              disabled
              className="h-10 w-full rounded-lg border border-line bg-slate-100 px-3 text-sm text-slate-600 cursor-not-allowed"
            />
          </div>

          <div>
            <label className="block text-xs font-medium text-slate-700 mb-1">
              Thông tin đề nghị điều chỉnh <span className="text-brand">*</span>
            </label>
            <input
              type="text"
              placeholder="Nhập giá trị chính xác cần cập nhật..."
              value={reportForm.requestedValue}
              onChange={(e) => setReportForm({ ...reportForm, requestedValue: e.target.value })}
              className="h-10 w-full rounded-lg border border-line bg-white px-3 text-sm outline-none focus:border-brand focus:ring-2 focus:ring-brand-soft"
            />
          </div>

          <div>
            <div className="flex items-center justify-between mb-1">
              <label className="text-xs font-medium text-slate-700">
                Lý do điều chỉnh <span className="text-brand">*</span>
              </label>
              <span className="text-[11px] text-muted">{reportForm.reason.length} / 1000</span>
            </div>
            <textarea
              rows={3}
              maxLength={1000}
              placeholder="Mô tả rõ sai sót so với hồ sơ gốc (CCCD, giấy khai sinh, quyết định phân lớp...)"
              value={reportForm.reason}
              onChange={(e) => setReportForm({ ...reportForm, reason: e.target.value })}
              className="w-full rounded-lg border border-line bg-white p-3 text-sm outline-none focus:border-brand focus:ring-2 focus:ring-brand-soft"
            />
          </div>

          <div>
            <label className="block text-xs font-medium text-slate-700 mb-1">
              Đính kèm minh chứng (nếu có: JPG, PNG, PDF — tối đa 10 MB)
            </label>
            <div className="flex items-center gap-2">
              <label className="inline-flex h-9 items-center gap-1.5 rounded-lg border border-line bg-slate-50 px-3 text-xs font-medium text-slate-700 hover:bg-slate-100 cursor-pointer">
                <Paperclip className="size-3.5" />
                <span>{uploadingProof ? "Đang tải..." : "Chọn tệp minh chứng"}</span>
                <input
                  type="file"
                  accept=".jpg,.jpeg,.png,.pdf"
                  onChange={handleProofUpload}
                  disabled={uploadingProof}
                  className="hidden"
                />
              </label>
              {reportForm.proofFileName && (
                <span className="text-xs text-emerald-700 font-medium truncate">
                  {reportForm.proofFileName}
                </span>
              )}
            </div>
          </div>
        </form>
      </Modal>
    </div>
  )
}
