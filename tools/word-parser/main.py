import io
import os
import shutil
import subprocess
import tempfile
from typing import Any, Dict

from fastapi import FastAPI, HTTPException
from fastapi.responses import Response
from pydantic import BaseModel

app = FastAPI(title="Word Parser Engine", description="Render E-DRL PDFs from Word template")

TEMPLATE_DIR = os.path.join(os.path.dirname(__file__), "templates")
DEFAULT_TEMPLATE = os.path.join(TEMPLATE_DIR, "template_drl_2026.docx")


class RenderRequest(BaseModel):
    formCode: str = "DRL_2026"
    templateVersion: str = "1.0"
    data: Dict[str, Any] = {}
    preview: bool = False


@app.get("/health")
def health_check():
    return {"status": "ok"}


def _render_via_docxtpl_and_libreoffice(request: RenderRequest) -> bytes | None:
    if not os.path.exists(DEFAULT_TEMPLATE):
        return None
    soffice = shutil.which("soffice") or shutil.which("libreoffice")
    if not soffice:
        return None
    try:
        from docxtpl import DocxTemplate  # type: ignore

        with tempfile.TemporaryDirectory() as tmpdir:
            doc = DocxTemplate(DEFAULT_TEMPLATE)
            doc.render(request.data)
            docx_path = os.path.join(tmpdir, "filled.docx")
            doc.save(docx_path)
            proc = subprocess.run(
                [soffice, "--headless", "--convert-to", "pdf", "--outdir", tmpdir, docx_path],
                capture_output=True,
                timeout=25,
                check=False,
            )
            pdf_path = os.path.join(tmpdir, "filled.pdf")
            if proc.returncode == 0 and os.path.exists(pdf_path):
                with open(pdf_path, "rb") as f:
                    return f.read()
    except Exception:
        return None
    return None


def _add_preview_watermark(pdf_bytes: bytes) -> bytes:
    try:
        from pypdf import PdfReader, PdfWriter  # type: ignore
        from reportlab.pdfgen import canvas  # type: ignore
        from reportlab.lib.pagesizes import A4  # type: ignore

        wm_buf = io.BytesIO()
        c = canvas.Canvas(wm_buf, pagesize=A4)
        c.saveState()
        c.setFillColorRGB(0.75, 0.15, 0.15, alpha=0.18)
        c.setFont("Helvetica-Bold", 32)
        c.translate(300, 420)
        c.rotate(35)
        c.drawCentredString(0, 0, "BAN XEM TRUOC - CHUA CO GIA TRI")
        c.restoreState()
        c.save()
        wm_buf.seek(0)

        wm_page = PdfReader(wm_buf).pages[0]
        reader = PdfReader(io.BytesIO(pdf_bytes))
        writer = PdfWriter()
        for page in reader.pages:
            page.merge_page(wm_page)
            writer.add_page(page)
        out_buf = io.BytesIO()
        writer.write(out_buf)
        return out_buf.getvalue()
    except Exception:
        return pdf_bytes


def _render_fallback_pdf(request: RenderRequest) -> bytes:
    student_name = str(request.data.get("studentName") or request.data.get("fullName") or "Sinh Vien")
    student_code = str(request.data.get("studentCode") or request.data.get("userCode") or "")
    total_score = str(request.data.get("totalScore") or request.data.get("studentTotal") or "0")
    watermark_cmd = (
        "0.85 0.2 0.2 rg /F1 20 Tf 110 420 Td (BAN XEM TRUOC - CHUA CO GIA TRI) Tj 0 0 0 rg\n"
        if request.preview
        else ""
    )
    content = (
        "BT\n"
        "/F1 14 Tf\n"
        "50 740 Td\n"
        "(TRUONG DAI HOC VIET NHAT - PHIEU DANH GIA DIEM REN LUYEN) Tj\n"
        "0 -30 Td\n"
        f"(Sinh vien: {student_name} {student_code} | Tong diem: {total_score}) Tj\n"
        "ET\n"
        f"BT\n{watermark_cmd}ET\n"
        "BT\n"
        "/F1 10 Tf\n"
        "50 180 Td\n"
        "([[SIG_STUDENT]]) Tj\n"
        "180 0 Td\n"
        "([[SIG_CLASS]]) Tj\n"
        "180 0 Td\n"
        "([[SIG_DEAN]]) Tj\n"
        "ET\n"
    )
    stream_bytes = content.encode("latin-1", errors="replace")
    stream_len = len(stream_bytes)

    pdf_str = (
        "%PDF-1.4\n"
        "1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n"
        "2 0 obj\n<< /Type /Pages /Kids [3 0 R] /Count 1 >>\nendobj\n"
        "3 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] /Contents 4 0 R /Resources << /Font << /F1 5 0 R >> >> >>\nendobj\n"
        f"4 0 obj\n<< /Length {stream_len} >>\nstream\n"
    )
    return (
        pdf_str.encode("latin-1")
        + stream_bytes
        + (
            "\nendstream\nendobj\n"
            "5 0 obj\n<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>\nendobj\n"
            "xref\n0 6\n0000000000 65535 f \n"
            "trailer\n<< /Size 6 /Root 1 0 R >>\nstartxref\n500\n%%EOF\n"
        ).encode("latin-1")
    )


@app.post("/render")
def render_pdf(request: RenderRequest):
    try:
        pdf_bytes = _render_via_docxtpl_and_libreoffice(request)
        if pdf_bytes is None:
            pdf_bytes = _render_fallback_pdf(request)
        elif request.preview:
            pdf_bytes = _add_preview_watermark(pdf_bytes)
        return Response(content=pdf_bytes, media_type="application/pdf")
    except Exception as e:
        raise HTTPException(status_code=500, detail=str(e))
