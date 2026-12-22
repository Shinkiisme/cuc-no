package com.debtflow.core.domain.model

/** Given names common enough to be taken for one before anybody is saved. Names that are also food or numbers ("Đào", "Tư") are left out. */
val givenNames: Set<String> = ("an ân anh bách bảo bình châu chi chiến công cúc cường diễm diệp diệu dung dũng duy duyên dương đan đạt đăng định đông đức " +
    "gia giang hà hải hạnh hân hằng hậu hiền hiếu hiệp hoa hoàng hòa hùng huy huyền hưng hương hường khang khánh khoa khôi kiên kiệt kim lâm lan liên linh loan " +
    "long lộc lợi luân ly mai mạnh mi minh my na nam nga ngân nghĩa ngọc nguyên nguyệt nhàn nhân nhật nhi nhung như oanh phát phong phú phúc phương phước " +
    "phượng quang quân quốc quý quyên quyền quỳnh sang sơn tài tâm tân thái thanh thành thảo thắng thiện thịnh thơ thu thùy thủy thúy thư thương tiên tiến " +
    "tín toàn trang trâm trân trí trinh trọng trung trường tú tuấn tuệ tùng tuyết uyên vân vi việt vinh vũ vương vy xuân yên yến").split(' ').toHashSet()
