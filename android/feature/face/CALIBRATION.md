# Hiệu chỉnh nhận diện khuôn mặt

Model: **YuNet** (tìm mặt) và **InsightFace w600k_r50** với trọng số nén 8 bit (nhận mặt, 512 số, file 44 MB, tên `insightface-w600k-r50-w8`). Trước đây là SFace int8 (128 số).

`FaceRecognitionConfig`: `minScore` **0,42** (trước 0,40), `minMargin` **0,10**, `minConfidence` **0,70**, `minBlurScore` **15**. `LiveFaces.SAME_AGAIN` giữ **0,55**.

Mẫu mặt lưu bằng model cũ không được so với model mới: chúng mang tên model khác, được tính là "chưa nhớ mặt". Người và nợ giữ nguyên.

## Cách đo
- LFW bản gốc: 1680 người có từ 2 ảnh. Bỏ 3 tên LFW ghi sai (Sepp_Blatter, Abdullah_Gul, Nora_Bendijo). CFP: 500 người, ảnh chính diện và ảnh quay ngang.
- Đăng ký bằng 1 hoặc 3 ảnh cỡ đầy đủ; thử bằng một ảnh khác. Nhóm 2–12 người, ngẫu nhiên hoặc gồm những người giống người đang thử nhất (theo trung bình bốn model); mỗi cỡ nhóm có lượt người đã đăng ký và lượt người lạ.
- Điều kiện: ảnh đầy đủ, mặt 40 px; mặt 90 px để thường, tối (0,2 lượng sáng cộng nhiễu), rất tối (0,08), rung, tối + rung, đèn vàng; CFP quay nhẹ và quay ngang.
- Người chia hai nửa (seed 1): nửa phát triển chọn ngưỡng, nửa đánh giá để báo cáo. Ngưỡng 0,40 là điểm tốt nhất với sai ≤ 0,05% trên nửa phát triển; 0,38 đã có sai 0,12%, nên lấy 0,42 cho có khoảng chừa.
- "Sai" là gợi ý sai tên, lấy ô tệ nhất trong các kiểu nhóm; "đúng" là trung bình.

## Kết quả trên nửa đánh giá
| Điều kiện | Đúng (mới, 0,42) | Sai | SFace cũ (0,40): đúng | SFace cũ: sai |
|---|---|---|---|---|
| đầy đủ | 98,6% | 0,00% | 97,5% | 6,21% |
| 40 px | 97,9% | 0,00% | 96,5% | 4,78% |
| thường | 98,7% | 0,00% | 97,4% | 4,53% |
| tối | 93,9% | 0,00% | 81,4% | 0,97% |
| rất tối | 59,4% | 0,00% | 10,1% | 0,14% |
| rung | 95,2% | 0,00% | 92,9% | 4,03% |
| tối + rung | 78,4% | 0,00% | 51,5% | 0,92% |
| đèn vàng | 95,2% | 0,00% | 91,8% | 2,63% |
| quay nhẹ | 98,0% | 0,00% | 97,6% | 5,56% |
| quay ngang | 76,2% | **0,36%** | 69,9% | 6,80% |

- Sai của SFace gần như toàn là **người lạ trong nhóm người giống nhau**; với nhóm ngẫu nhiên là 0,2–0,4%.
- 0,36% ở quay ngang là đúng một người trong CFP, có ở mọi ngưỡng từ 0,38 đến 0,48. Chỉ ô này vượt mức 0,1%.
- 52 người trong LFW có tên châu Á (cả hai nửa, 0,42): sai 0,00%, đúng 99,0% thường, 95,0% tối, 76,0% rất tối. Quá ít để kết luận; ở 0,36 đã có một lần nhầm.

## Ảnh tối
Chỉnh sáng trước khi tìm mặt (gamma hoặc CLAHE) không đáng làm: với model mới, gamma đổi tối 95,1 → 93,3, rất tối 62,5 → 65,5, tối + rung 83,0 → 77,1 (đo ở 0,40). Với SFace ở ngưỡng cũ nó còn làm tăng gợi ý sai.

## Đã so
| Model | Đúng: thường / tối / rất tối (ngưỡng riêng) | Ghi chú |
|---|---|---|
| w600k_r50 nén 8 bit | 99,1 / 95,1 / 62,5 | chọn |
| AdaFace IR50 | 98,3 / 92,4 / 57,4 | |
| EdgeFace base | 98,5 / 90,2 / 51,1 | OpenCV 4.12 tính sai model này |
| w600k_mbf | 93,0 / 70,7 / 17,8 | |
| SFace int8 | 81,9 / 36,5 / 0,1 | ngưỡng phải lên 0,57 mới đạt mức sai |

SCRFD 2.5G tìm được nhiều mặt rất tối hơn YuNet (rất tối đúng 76,7 thay vì 59,4) nhưng quay ngang kém hẳn (52,1 thay vì 76,2), chậm hơn khoảng 4 lần và cần thêm bộ giải mã. Giữ YuNet.

## Tốc độ và bộ nhớ
- Máy tính, OpenCV DNN 4.12: một mặt 137 ms (1 luồng) hoặc 41 ms (4 luồng), SFace là 24 / 10 ms.
- `enableWinograd(false)`: bật thì nhanh hơn khoảng 1,4 lần nhưng model giữ gần 800 MB thay vì khoảng 360 MB, và trên máy ảo 2 GB Android bắt đầu đóng ứng dụng khác.
- Vì mỗi mặt chậm hơn, `LiveFaces` chỉ quên một mặt khi nó vắng khỏi các khung hình hơn 1 giây, hoặc 4 giây không có khung nào.
- `RecognizerTest` (chạy trên máy ảo) kiểm tra Kotlin ra đúng vector đã đo bằng Python.

## Độ mờ
Điểm mờ là phương sai Laplacian của mặt **đã căn chỉnh 112×112**, ngưỡng 15 (làm mờ Gauss sigma 3 bị loại 75%, sigma 4 bị loại 98%). Cắt thô từ ảnh thì sai: mặt càng nhỏ điểm càng cao. `FaceEnrollmentManager` áp cùng ngưỡng.

## Tìm mặt: ảnh cận và ảnh nhóm lớn
Ảnh dọc 960×1280 chỉ có một mặt, tỉ lệ dùng được:

| Bề rộng mặt / ảnh | 0,45 | 0,65 | 0,85 | 1,00 |
|---|---|---|---|---|
| Một lượt 1280 | 99,5% | 55,3% | 5,8% | 0,5% |
| Thêm lượt nửa cỡ khi không thấy mặt rõ | 100% | 94,7% | 89,3% | 91,3% |

Ảnh ghép 4000×3000: cạnh dài 1280 và 1920 đều tìm thấy gần hết mặt từ 60 px; giữ 1280 (nhanh hơn khoảng 2,4 lần).

## Giấy phép
Trọng số InsightFace (buffalo_l): chỉ cho nghiên cứu phi thương mại, ghi công InsightFace (deepinsight/insightface, ArcFace, WebFace600K). YuNet: MIT.

## Giới hạn
- Chưa đo trên người Việt và chưa thử trên điện thoại thật; tối, rung, mặt nhỏ là giả lập.
- "0,00%" là không thấy trong giả lập này, không phải bảo đảm. Người dùng vẫn phải xác nhận từng tên.

## Cách lặp lại
Script không nằm trong repo. File model: lấy `w600k_r50.onnx` trong `buffalo_m.zip` (InsightFace v0.7, SHA-256 `d98264bd…edca9`), đổi trọng số Conv/Gemm/MatMul sang int8 theo từng kênh kèm `DequantizeLinear`. Vector giống bản gốc (cosine ≥ 0,997).
