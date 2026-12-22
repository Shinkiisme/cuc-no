# Hiệu chỉnh ngưỡng nhận diện khuôn mặt

Giá trị trong `FaceRecognitionConfig`: `minScore` **0.40**, `minMargin` **0.10** (giữ nguyên), `minConfidence` **0.70** (giữ nguyên), `minBlurScore` **15** (trước đây tắt).

## Dữ liệu và cách đo
- LFW bản gốc, không căn chỉnh (`lfw.tgz`, https://ndownloader.figshare.com/files/5976018). Tối đa 6 ảnh mỗi người: 9674 ảnh, 5749 người.
- Python, `opencv-python-headless` 4.12.0, đúng hai file ONNX trong `assets/models`, làm theo `OpenCvFaceEngine` và `FaceMatcher` (ảnh tối đa 1280, ngưỡng detector 0.6, `alignCrop`, chuẩn hoá L2, lấy điểm cao nhất mỗi người, hai mặt cùng một người thì bỏ cả hai). Mỗi ảnh LFW lấy khuôn mặt gần tâm nhất.
- Chia **người** làm hai nửa ngẫu nhiên (seed 1): nửa phát triển để chọn ngưỡng, nửa đánh giá để báo cáo.
- Mỗi "ảnh nhóm" giả lập: 4–10 người đã đăng ký (1–3 ảnh mỗi người, ảnh cỡ đầy đủ) và 1–4 người lạ; 4000 ảnh nhóm mỗi cỡ mặt. Mặt dò được giữ nguyên cỡ (`full`) hoặc thu nhỏ ảnh để mặt rộng 60/50/40/30 px.
- Chọn ngưỡng: tìm lưới `minScore` 0.30–0.70 và `minMargin` 0–0.16 với gợi ý sai ≤ 0,5%. Trên nửa phát triển, sai cao nhất chỉ 0,06%, đúng nhiều nhất ở 0.35 (97,9%). Chọn 0.40 (đúng 97,3%, sai 0,02%) để chừa khoảng an toàn cho dữ liệu thật. `minMargin` gần như không ảnh hưởng trên nhóm ngẫu nhiên nên giữ 0.10 cho an toàn (xem "Nhóm người giống nhau"). `minConfidence` 0.8 cho kết quả như 0.7; 0.9 mất khoảng 1,4 điểm đúng.

## Kết quả trên nửa đánh giá
Bảng này đo với `minMargin` 0.05; mức 0.10 đang dùng thấp hơn khoảng 0,1 điểm đúng ở nhóm ngẫu nhiên. "Sai" là gợi ý sai tên; "chọn tay" là tỉ lệ người đã đăng ký không được gợi ý (người lạ không được gợi ý là đúng).

| Cỡ mặt | Sai (đã đăng ký) | Sai (người lạ) | Đúng | Chọn tay | Cũ (0.65/0.10, không lọc mờ): đúng |
|---|---|---|---|---|---|
| đầy đủ | 0,00% | 0,00% | 98,3% | 1,7% | 58,7% |
| 60 px | 0,00% | 0,00% | 98,2% | 1,8% | 58,1% |
| 50 px | 0,00% | 0,00% | 98,0% | 2,0% | 56,4% |
| 40 px | 0,00% | 0,00% | 97,0% | 3,0% | 52,1% |
| 30 px (mẫu nhỏ hơn, ~1/5) | 0,02% | 0,09% | 95,1% | 4,9% | 40,1% |

Với ngưỡng cũ, sai là 0,00% ở mọi cỡ.

## Nhóm người giống nhau
Bạn bè thường cùng độ tuổi, cùng vùng nên giống nhau hơn nhóm ngẫu nhiên. Thử trường hợp khó nhất có thể dựng từ LFW: mỗi nhóm gồm một người và những người có mặt gần nhất với họ, người lạ cũng lấy từ nhóm gần đó (2500 ảnh nhóm, nửa đánh giá, `minScore` 0.40).

| Cỡ mặt | `minMargin` | Sai (đã đăng ký) | Sai (người lạ) | Đúng |
|---|---|---|---|---|
| đầy đủ | 0.05 | 0,06% | 0,00% | 97,5% |
| đầy đủ | **0.10** | 0,06% | 0,00% | 96,6% |
| 40 px | 0.05 | 0,03% | 0,03% | 96,5% |
| 40 px | **0.10** | 0,06% | 0,02% | 95,7% |

## Độ mờ
Điểm mờ là phương sai Laplacian của mặt **đã căn chỉnh 112×112**. Cách cũ (cắt thô từ ảnh) bị sai: mặt càng nhỏ điểm càng cao (trung vị 168 ở ảnh đầy đủ, 2643 ở mặt 20 px).

Đo trên khoảng 990 ảnh của nửa phát triển. Làm mờ Gauss với sigma tính theo pixel của mặt 112×112:

| Ảnh | Độ giống cùng người (trung vị) | Bị loại ở ngưỡng 15 |
|---|---|---|
| nét / mặt 40 px | 0,70 / 0,68 | 0,0% / 0,3% |
| mờ sigma 2 | 0,67 | 14% |
| mờ sigma 3 | 0,61 | 75% |
| mờ sigma 4 | 0,54 | 98% |
| mặt 20 px | 0,57 | 7% |

Ảnh đăng ký mờ sigma 4 làm tỉ lệ cặp cùng người dưới 0.40 tăng từ 2,2% lên 19,7%, nên `FaceEnrollmentManager` cũng áp ngưỡng này. Bộ lọc mờ không làm giảm gợi ý sai một cách đo được, và không bắt được hết mặt quá nhỏ.

## Giới hạn
- LFW chủ yếu là người nổi tiếng phương Tây, ảnh báo chí; chưa đo trên người Việt, nơi độ giống giữa người khác nhau có thể cao hơn.
- Chưa thử trên camera điện thoại; mặt nhỏ và mờ là giả lập (không có mờ chuyển động, thiếu sáng, góc nghiêng mạnh).
- Bản OpenCV trên Android và cách giải mã ảnh có thể lệch đôi chút.
- "0,00%" chỉ là không thấy trong giả lập này (các lượt dùng lại cùng một tập ảnh), không phải bảo đảm. Người dùng vẫn phải xác nhận từng tên.

## Cách lặp lại
Script không nằm trong repo. Ngoài repo: `uv venv`, cài `opencv-python-headless==4.12.*` và `numpy`, tải và giải nén LFW. Với mỗi ảnh và mỗi biến thể (`full`, thu nhỏ, làm mờ), lưu embedding, độ tin cậy và điểm mờ vào `.npz`; biến thể mờ và 30/20 px chỉ chạy trên ảnh có `crc32(tên file) % 5 == 0`. Sau đó giả lập và dò lưới như mục "Dữ liệu và cách đo".

## Đo thêm: cách tính điểm, lưới ngưỡng, ảnh cận và ảnh nhóm lớn
Cùng LFW và hai model, máy tính để bàn. Người chia hai nửa; số dưới là nửa 0 (nửa 1 lệch không quá 0,6 điểm), 3000 ảnh nhóm mỗi ô, `minScore` 0.40, `minMargin` 0.10.

| Nhóm | Ảnh mỗi người | Đúng (mặt đầy đủ / 40 px) | Sai, trên mọi mặt | Đúng nếu lấy trung bình mẫu |
|---|---|---|---|---|
| ngẫu nhiên | 1 | 97,8 / 97,0% | 0,00% | như trên |
| ngẫu nhiên | 2 | 99,1 / 98,5% | 0,00% | 99,2 / 98,7% |
| ngẫu nhiên | 3 | 99,1 / 98,7% | 0,00% | 99,2 / 98,8% |
| giống nhau | 1 | 97,2 / 96,3% | ≤ 0,01% | như trên |
| giống nhau | 2 | 98,3 / 97,9% | ≤ 0,01% | 98,6 / 98,2% |
| giống nhau | 3 | 98,3 / 98,0% | 0,00% | 98,6 / 98,3% |

- Lưới `minScore` 0.30–0.55 × `minMargin` 0–0.15: không ô nào sai quá 0,05%; 0.40/0.10 cách ô tốt nhất dưới 1,5 điểm. Giữ nguyên.
- Trung bình mẫu chỉ hơn lấy điểm cao nhất 0,1–0,6 điểm. Giữ lấy điểm cao nhất.

### Ảnh cận (một mặt lấp ảnh dọc 960×1280, 206 ảnh)
| Bề rộng mặt / ảnh | 0,45 | 0,55 | 0,65 | 0,75 | 0,85 | 1,00 |
|---|---|---|---|---|---|---|
| Dùng được, một lượt 1280 | 99,5% | 89,3% | 55,3% | 19,9% | 5,8% | 0,5% |
| Thêm lượt nửa cỡ khi không thấy mặt rõ | 100% | 98,1% | 94,7% | 94,2% | 89,3% | 91,3% |

"Dùng được": tìm thấy, không mờ, giống ảnh gốc ≥ 0.6.

### Ảnh nhóm lớn (ảnh ghép 4000×3000): cạnh dài 1280 so với 1920
| Mặt trong ảnh gốc | 60 px | 90 px | 120 px | ≥ 180 px |
|---|---|---|---|---|
| Tìm thấy, 1280 / 1920 | 99,7 / 100% | 100 / 100% | 100 / 100% | 100 / 100% |
| Cùng người ≥ 0.40, 1280 / 1920 | 75,1 / 94,7% | 94,4 / 97,3% | 97,7 / 98,0% | ~97 / ~97% |

Giữ 1280: không mất mặt; 1920 chỉ giúp nhận ra mặt rất nhỏ, mà tốn khoảng 2,4 lần thời gian dò (77 so với 32 ms trên máy tính) và bỏ sót mặt cận nhiều hơn.
