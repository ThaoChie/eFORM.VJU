import { ArrowLeft, Save } from "lucide-react"
import { useState, useEffect } from "react"
import { useNavigate, useParams } from "react-router-dom"
import { toast } from "react-hot-toast"
import {
  Button,
  Card,
  Input,
  PageTitle,
  Select,
  Textarea,
} from "../../../components/ui/Primitives"
import { client } from "../../../lib/axios/client"

export default function FieldCodeCreatePage() {
  const navigate = useNavigate();
  const { id } = useParams();
  const isEdit = !!id;

  const [form, setForm] = useState({
    fieldCode: "",
    fieldName: "",
    dataType: "STRING",
    category: "COMMON",
    isRequired: false,
    minValue: "",
    maxValue: "",
    regexPattern: "",
    description: "",
    isActive: true,
  });

  const [loading, setLoading] = useState(false);
  const [fetching, setFetching] = useState(isEdit);
  const [notFound, setNotFound] = useState(false);
  const [categories, setCategories] = useState([
    "COMMON",
    "HEADER",
    "FOOTER",
    "ACADEMIC",
    "DISCIPLINE",
    "STUDENT_INFO",
    "CRITERIA",
    "SIGNATURE",
    "SUMMARY",
  ]);

  useEffect(() => {
    client.get("/fields/categories")
      .then((res) => {
        if (Array.isArray(res) && res.length > 0) {
          setCategories((prev) => Array.from(new Set([...prev, ...res])));
        }
      })
      .catch(() => {});
  }, []);

  useEffect(() => {
    if (isEdit) {
      const loadField = async () => {
        setFetching(true);
        setNotFound(false);
        try {
          const item = await client.get(`/fields/${id}`);
          if (item && item.id) {
            setForm({
              fieldCode: item.fieldCode || "",
              fieldName: item.fieldName || "",
              dataType: item.dataType || "STRING",
              category: item.category || "COMMON",
              isRequired: Boolean(item.isRequired),
              minValue: item.minValue !== null && item.minValue !== undefined ? String(item.minValue) : "",
              maxValue: item.maxValue !== null && item.maxValue !== undefined ? String(item.maxValue) : "",
              regexPattern: item.regexPattern || "",
              description: item.description || "",
              isActive: item.isActive !== undefined ? item.isActive : true,
            });
          } else {
            setNotFound(true);
            toast.error("Không tìm thấy trường thông tin.");
          }
        } catch (e) {
          setNotFound(true);
          toast.error(e?.response?.data?.message || e?.message || "Không tìm thấy trường thông tin.");
        } finally {
          setFetching(false);
        }
      };
      loadField();
    }
  }, [id, isEdit]);

  const handleSubmit = async () => {
    const trimmedCode = String(form.fieldCode || "").trim();
    const trimmedName = String(form.fieldName || "").trim();
    if (!trimmedCode || !trimmedName) {
      toast.error("Vui lòng nhập Mã trường và Tên trường");
      return;
    }
    if (trimmedCode.length > 100) {
      toast.error("Mã trường thông tin không được vượt quá 100 ký tự.");
      return;
    }
    if (!/^[a-z][a-z0-9_]*$/.test(trimmedCode)) {
      toast.error("ERR-042: Mã trường phải tuân thủ định dạng snake_case (bắt đầu bằng chữ thường, gồm chữ thường, số, gạch dưới).");
      return;
    }
    
    const hasMin = form.minValue !== "" && form.minValue !== null && form.minValue !== undefined;
    const hasMax = form.maxValue !== "" && form.maxValue !== null && form.maxValue !== undefined;
    const payload = {
      ...form,
      fieldCode: trimmedCode,
      fieldName: trimmedName,
      minValue: hasMin ? Number(form.minValue) : null,
      maxValue: hasMax ? Number(form.maxValue) : null,
    };

    if (payload.minValue !== null && payload.maxValue !== null && payload.minValue > payload.maxValue) {
      toast.error("Giá trị nhỏ nhất phải nhỏ hơn hoặc bằng giá trị lớn nhất.");
      return;
    }

    setLoading(true);
    try {
      if (isEdit) {
        await client.put(`/fields/${id}`, payload);
        toast.success("Cập nhật trường thông tin thành công");
      } else {
        await client.post("/fields", payload);
        toast.success("Thêm trường thông tin thành công");
      }
      navigate("/admin/field-codes");
    } catch (e) {
      toast.error(e.response?.data?.message || e.message || "Lỗi lưu trường thông tin");
    } finally {
      setLoading(false);
    }
  };

  if (fetching) {
    return <div className="p-8 text-center text-muted">Đang tải thông tin trường...</div>;
  }

  if (isEdit && notFound) {
    return (
      <Card className="p-8 text-center space-y-4">
        <p className="text-red-600 font-semibold">Không tìm thấy trường thông tin có mã #{id}.</p>
        <div>
          <Button variant="secondary" onClick={() => navigate("/admin/field-codes")}>
            <ArrowLeft className="size-4" />
            Quay lại danh sách
          </Button>
        </div>
      </Card>
    );
  }

  return (
    <>
      <PageTitle
        title={isEdit ? "Chỉnh sửa trường thông tin" : "Thêm trường thông tin"}
        description="Thông tin sẽ được ghi nhận trực tiếp vào hệ thống."
      />
      <div className="space-y-4 w-full">
        <Card>
          <h2 className="mb-4 font-semibold">Thông tin chung</h2>
          <div className="grid gap-4 md:grid-cols-2">
            <Input
              label="Mã trường *"
              placeholder="Ví dụ: student_name"
              maxLength={100}
              value={form.fieldCode}
              onChange={e => setForm({...form, fieldCode: e.target.value})}
              disabled={isEdit}
            />
            <Input
              label="Tên trường *"
              placeholder="Tên hiển thị"
              maxLength={255}
              value={form.fieldName}
              onChange={e => setForm({...form, fieldName: e.target.value})}
            />
            <Select 
              label="Nhóm trường"
              value={form.category}
              onChange={e => setForm({...form, category: e.target.value})}
            >
              {categories.map((cat) => (
                <option key={cat} value={cat}>{cat}</option>
              ))}
            </Select>
            <Select 
              label="Kiểu dữ liệu"
              value={form.dataType}
              onChange={e => setForm({...form, dataType: e.target.value})}
            >
              <option value="STRING">STRING (Chuỗi)</option>
              <option value="NUMBER">NUMBER (Số)</option>
              <option value="DATE">DATE (Ngày tháng)</option>
              <option value="BOOLEAN">BOOLEAN (Đúng/Sai)</option>
              <option value="FILE">FILE (Tập tin)</option>
              <option value="SIGNATURE">SIGNATURE (Chữ ký)</option>
            </Select>
            <Select 
              label="Trạng thái hiệu lực"
              value={form.isActive ? "ACTIVE" : "INACTIVE"}
              onChange={e => setForm({...form, isActive: e.target.value === "ACTIVE"})}
            >
              <option value="ACTIVE">Đang hiệu lực</option>
              <option value="INACTIVE">Vô hiệu hóa</option>
            </Select>
          </div>
        </Card>
        
        <Card>
          <h2 className="mb-4 font-semibold">Quy tắc xác thực (Không bắt buộc)</h2>
          <div className="grid gap-4 md:grid-cols-2">
            <label className="flex items-center gap-2 md:col-span-2">
              <input 
                type="checkbox" 
                className="rounded border-line text-brand focus:ring-brand" 
                checked={form.isRequired}
                onChange={e => setForm({...form, isRequired: e.target.checked})}
              />
              Bắt buộc nhập
            </label>
            <Input
              label="Giá trị nhỏ nhất"
              type="number"
              placeholder="Chỉ áp dụng cho NUMBER"
              value={form.minValue}
              onChange={e => setForm({...form, minValue: e.target.value})}
            />
            <Input
              label="Giá trị lớn nhất"
              type="number"
              placeholder="Chỉ áp dụng cho NUMBER"
              value={form.maxValue}
              onChange={e => setForm({...form, maxValue: e.target.value})}
            />
            <div className="md:col-span-2">
              <Input
                label="Biểu thức chính quy (Regex Pattern)"
                placeholder="Ví dụ: ^[A-Z0-9]+$"
                value={form.regexPattern}
                onChange={e => setForm({...form, regexPattern: e.target.value})}
              />
            </div>
            <div className="md:col-span-2">
              <Textarea
                label="Ghi chú / Mô tả"
                value={form.description}
                onChange={e => setForm({...form, description: e.target.value})}
              />
            </div>
          </div>
        </Card>

        <div className="sticky bottom-0 flex justify-end gap-2 rounded-lg border border-line bg-white p-4">
          <Button onClick={() => navigate(-1)} disabled={loading}>
            <ArrowLeft className="size-4" />
            Quay lại
          </Button>
          <Button variant="primary" onClick={handleSubmit} disabled={loading}>
            <Save className="size-4" />
            {loading ? "Đang xử lý..." : "Lưu hệ thống"}
          </Button>
        </div>
      </div>
    </>
  )
}
