import { FileDown, Lock } from "lucide-react"
import { useState, useEffect, useMemo } from "react"
import { toast } from "react-hot-toast"
import { useAuthStore } from "../../stores/useAuthStore"
import {
  ActionViewButton,
  Button,
  FilterBar,
  PageTitle,
  Pagination,
  Select,
  Table,
} from "../../components/ui/Primitives"
import PdfViewer from "../../components/ui/PdfViewer"
import { client } from "../../lib/axios/client"

export default function DeanReportPage({ school = false }) {
  const currentUser = useAuthStore((s) => s.user)
  const [data, setData] = useState([])
  const [loading, setLoading] = useState(true)
  const [exporting, setExporting] = useState(false)
  const [activePdfUrl, setActivePdfUrl] = useState(null)
  const [selectedFormForPdf, setSelectedFormForPdf] = useState(null)

  // Pagination
  const [page, setPage] = useState(1)
  const [pageSize, setPageSize] = useState(10)
  const [totalPages, setTotalPages] = useState(1)
  const [totalElements, setTotalElements] = useState(0)

  // Dropdown options
  const [classes, setClasses] = useState([])
  const [departments, setDepartments] = useState([])
  const [semesters, setSemesters] = useState([])

  // Filters
  const [keyword, setKeyword] = useState("")
  const [classId, setClassId] = useState("")
  const [deptId, setDeptId] = useState("")
  const [semesterId, setSemesterId] = useState("")
  const [academicCohort, setAcademicCohort] = useState("")
  const [rankingFilter, setRankingFilter] = useState("")

  // Fetch initial dropdown metadata
  useEffect(() => {
    const fetchMetadata = async () => {
      try {
        const [clsRes, deptRes, semRes] = await Promise.allSettled([
          client.get("/classes"),
          client.get("/departments"),
          client.get("/semesters"),
        ])
        if (clsRes.status === "fulfilled" && clsRes.value) {
          const allClasses = Array.isArray(clsRes.value) ? clsRes.value : clsRes.value.content || []
          if (!school && currentUser?.departmentId) {
            setClasses(
              allClasses.filter(
                (c) =>
                  String(c.departmentId || c.department?.id || "") === String(currentUser.departmentId)
              )
            )
          } else {
            setClasses(allClasses)
          }
        }
        if (deptRes.status === "fulfilled" && deptRes.value) {
          setDepartments(Array.isArray(deptRes.value) ? deptRes.value : deptRes.value.content || [])
        }
        if (semRes.status === "fulfilled" && semRes.value) {
          setSemesters(Array.isArray(semRes.value) ? semRes.value : semRes.value.content || [])
        }
      } catch (e) {
        console.warn("Could not load full metadata dropdowns", e)
      }
    }
    fetchMetadata()
  }, [])

  // Fetch report data
  const fetchReport = async (overrides = {}) => {
    setLoading(true)
    try {
      const p = overrides.page ?? page
      const kw = overrides.keyword ?? keyword
      const cId = overrides.classId ?? classId
      const dId = overrides.deptId ?? deptId
      const sId = overrides.semesterId ?? semesterId
      const cohort = overrides.academicCohort ?? academicCohort

      const params = {
        page: p - 1,
        size: pageSize,
      }
      if (kw.trim()) params.studentCode = kw.trim()
      if (cId) params.classId = cId
      if (school && dId) params.deptId = dId
      if (sId) params.semesterId = sId
      if (cohort) params.academicCohort = cohort

      const res = await client.get("/reports/aggregate", { params })
      const content = res?.content || (Array.isArray(res) ? res : [])
      setData(content)
      setTotalPages(res?.totalPages || 1)
      setTotalElements(res?.totalElements || content.length)
    } catch (err) {
      console.error("Lỗi nạp báo cáo:", err)
      toast.error("Không thể nạp dữ liệu báo cáo")
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => {
    fetchReport()
  }, [page, pageSize, classId, deptId, semesterId, academicCohort])

  const cohortOptions = useMemo(() => {
    const set = new Set(["2022 - 2026", "2023 - 2027", "2024 - 2028", "2025 - 2029"])
    classes.forEach((c) => c.academicCohort && set.add(c.academicCohort))
    data.forEach((d) => d.academicCohort && set.add(d.academicCohort))
    return Array.from(set)
  }, [classes, data])

  const filteredData = useMemo(() => {
    if (!rankingFilter) return data
    return data.filter((r) => (r.ranking || "").toLowerCase() === rankingFilter.toLowerCase())
  }, [data, rankingFilter])

  const handleSearchSubmit = (e) => {
    e?.preventDefault?.()
    setPage(1)
    fetchReport()
  }

  // Export Excel (gọi qua axios client trỏ đúng backend API origin + Authorization header)
  const handleExportExcel = async () => {
    setExporting(true)
    try {
      const params = {}
      if (keyword.trim()) params.studentCode = keyword.trim()
      if (classId) params.classId = classId
      if (school && deptId) params.deptId = deptId
      if (semesterId) params.semesterId = semesterId
      if (academicCohort) params.academicCohort = academicCohort

      const res = await client.get("/reports/export-excel", {
        params,
        responseType: "blob",
      })
      const blob = res?.data instanceof Blob ? res.data : new Blob([res])
      const url = window.URL.createObjectURL(blob)
      const a = document.createElement("a")
      a.href = url
      a.download = `Bao_cao_DRL_${school ? "Toan_truong" : "Khoa"}.xlsx`
      document.body.appendChild(a)
      a.click()
      window.URL.revokeObjectURL(url)
      document.body.removeChild(a)
      toast.success("Xuất file Excel báo cáo thành công!")
    } catch (err) {
      toast.error("Lỗi xuất file Excel: " + (err.message || "Lỗi hệ thống"))
    } finally {
      setExporting(false)
    }
  }

  // View PDF (chỉ mở được với phiếu DEAN_APPROVED và luôn lấy Presigned URL từ backend)
  const handleViewPdf = async (row) => {
    if (row.status !== "DEAN_APPROVED") {
      toast.error("ERR-046: Phiếu chưa được Trưởng khoa ký duyệt hoàn tất.")
      return
    }
    if (row.pdfFileUrl && (row.pdfFileUrl.startsWith("http://") || row.pdfFileUrl.startsWith("https://"))) {
      setActivePdfUrl(row.pdfFileUrl)
      setSelectedFormForPdf(row)
      return
    }
    try {
      const res = await client.get(`/reports/forms/${row.id}/pdf`)
      const pdfUrl = res?.data || res
      if (pdfUrl && typeof pdfUrl === "string" && pdfUrl.trim()) {
        setActivePdfUrl(pdfUrl)
        setSelectedFormForPdf(row)
      } else {
        toast.error("Phiếu này chưa hoàn tất xuất bản file PDF đã ký.")
      }
    } catch (e) {
      toast.error(e?.response?.data?.message || "Biểu mẫu chưa có file PDF hoàn thiện hoặc chưa ký số đủ các cấp.")
    }
  }

  return (
    <>
      <PageTitle
        title={school ? "Báo cáo toàn trường" : "Báo cáo khoa"}
        description="Dữ liệu phiếu điểm rèn luyện tổng hợp từ hệ thống cơ sở dữ liệu."
        action={
          <Button
            variant="secondary"
            loading={exporting}
            disabled={exporting}
            onClick={handleExportExcel}
          >
            <FileDown className="size-4 mr-1.5" />
            Xuất Excel báo cáo
          </Button>
        }
      />

      {(() => {
        let extraCount = 0;
        if (classId) extraCount++;
        if (school && deptId) extraCount++;
        if (semesterId) extraCount++;
        if (academicCohort) extraCount++;
        if (rankingFilter) extraCount++;

        return (
          <FilterBar
            searchQuery={keyword}
            onSearchChange={setKeyword}
            searchPlaceholder="Tìm kiếm theo mã sinh viên hoặc họ tên..."
            onSearch={handleSearchSubmit}
            onReset={() => {
              setKeyword("")
              setClassId("")
              if (school) setDeptId("")
              setSemesterId("")
              setAcademicCohort("")
              setRankingFilter("")
              setPage(1)
              fetchReport({ page: 1, keyword: "", classId: "", deptId: "", semesterId: "", academicCohort: "" })
            }}
            extraFilterCount={extraCount}
            cols={school ? 5 : 4}
          >
            <Select
              label="Lớp"
              value={classId}
              onChange={(e) => {
                setClassId(e.target.value)
                setPage(1)
              }}
            >
              <option value="">Tất cả lớp</option>
              {classes.map((c) => (
                <option key={c.id} value={c.id}>
                  {c.className || c.classCode}
                </option>
              ))}
            </Select>

            {school && (
              <Select
                label="Khoa quản lý"
                value={deptId}
                onChange={(e) => {
                  setDeptId(e.target.value)
                  setPage(1)
                }}
              >
                <option value="">Tất cả khoa quản lý</option>
                {departments.map((d) => (
                  <option key={d.id} value={d.id}>
                    {d.deptName || d.deptCode}
                  </option>
                ))}
              </Select>
            )}

            <Select
              label="Học kỳ"
              value={semesterId}
              onChange={(e) => {
                setSemesterId(e.target.value)
                setPage(1)
              }}
            >
              <option value="">Tất cả học kỳ</option>
              {semesters.map((s) => (
                <option key={s.id} value={s.id}>
                  {s.semesterName || s.semesterCode}
                </option>
              ))}
            </Select>

            <Select
              label="Niên khóa"
              value={academicCohort}
              onChange={(e) => {
                setAcademicCohort(e.target.value)
                setPage(1)
              }}
            >
              <option value="">Tất cả niên khóa</option>
              {cohortOptions.map((c) => (
                <option key={c} value={c}>
                  {c}
                </option>
              ))}
            </Select>

            <Select
              label="Xếp loại"
              value={rankingFilter}
              onChange={(e) => setRankingFilter(e.target.value)}
            >
              <option value="">Tất cả xếp loại</option>
              {["Xuất sắc", "Tốt", "Khá", "Trung bình", "Yếu", "Kém"].map((rk) => (
                <option key={rk} value={rk}>
                  {rk}
                </option>
              ))}
            </Select>
          </FilterBar>
        );
      })()}

      <div className="mt-4">
        <Table
          loading={loading}
          rows={filteredData}
          columns={[
            {
              key: "stt",
              title: "STT",
              render: (_, i) => (page - 1) * pageSize + i + 1,
            },
            {
              key: "name",
              title: "Họ và tên",
              render: (r) => (
                <span className="font-medium text-slate-800">
                  {r.studentName || "Sinh viên"}
                </span>
              ),
            },
            {
              key: "code",
              title: "Mã sinh viên",
              render: (r) => (
                <span className="font-mono text-xs text-slate-700">
                  {r.studentCode || "—"}
                </span>
              ),
            },
            {
              key: "class",
              title: "Lớp",
              render: (r) => r.className || "—",
            },
            {
              key: "year",
              title: "Niên khóa",
              render: (r) => r.academicCohort || "—",
            },
            {
              key: "faculty",
              title: "Khoa",
              render: (r) => r.departmentName || "—",
            },
            {
              key: "score",
              title: "Tổng điểm ĐRL",
              render: (r) => {
                const score = r.finalTotal != null ? r.finalTotal : (r.classTotal != null ? r.classTotal : r.studentTotal)
                return (
                  <span className="font-medium text-slate-900">
                    {score != null ? score : "0"}
                  </span>
                )
              },
            },
            {
              key: "rank",
              title: "Xếp loại",
              render: (r) => (
                <span className="text-xs text-slate-700">
                  {r.ranking || "—"}
                </span>
              ),
            },
            {
              key: "pdf",
              title: "Thao tác",
              render: (r) => {
                const isSigned = r.status === "DEAN_APPROVED"
                return (
                  <div className="flex items-center gap-1">
                    {isSigned ? (
                      <ActionViewButton
                        label="Xem PDF biểu mẫu đã ký"
                        onClick={() => handleViewPdf(r)}
                      />
                    ) : (
                      <span
                        className="inline-flex items-center gap-1 rounded-md border border-slate-200 bg-slate-50 px-2 py-1 text-[11px] text-slate-400 cursor-not-allowed"
                        title="Chỉ xem được PDF sau khi Trưởng khoa đã ký duyệt hoàn tất"
                      >
                        <Lock className="size-3" />
                        Chưa ký
                      </span>
                    )}
                  </div>
                )
              },
            },
          ]}
        />
      </div>

      {/* Phân trang chuẩn hệ thống */}
      <Pagination
        currentPage={page}
        pageSize={pageSize}
        totalItems={totalElements}
        onPageChange={setPage}
        onPageSizeChange={setPageSize}
        className="mt-4 rounded-xl border border-line"
      />

      {/* Modal xem PDF */}
      {activePdfUrl && (
        <PdfViewer
          pdfUrl={activePdfUrl}
          fileName={`Phieu_DRL_${selectedFormForPdf?.studentCode || "VJU"}.pdf`}
          onClose={() => {
            setActivePdfUrl(null)
            setSelectedFormForPdf(null)
          }}
        />
      )}
    </>
  )
}
