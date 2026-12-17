Date.prototype.format = function (format) {
    var o = {
        "M+": this.getMonth() + 1, //month
        "d+": this.getDate(), //day
        "h+": this.getHours(), //hour
        "m+": this.getMinutes(), //minute
        "s+": this.getSeconds(), //second
    };
    if (/(y+)/.test(format)) format = format.replace(RegExp.$1,
        (this.getFullYear() + "").substr(4 - RegExp.$1.length));
    for (var k in o) if (new RegExp("(" + k + ")").test(format))
        format = format.replace(RegExp.$1,
            RegExp.$1.length == 1 ? o[k] :
                ("00" + o[k]).substr(("" + o[k]).length));
    return format;
};

today = function (channel) {
    return encodeURIComponent(channel);
};

// on document, because this script runs before the page has any links
$(document).on('click', '.locklink', function () {
    var link = $(this);
    // a double click must not toggle twice
    if (link.data('busy')) return false;
    link.data('busy', true);
    $.post('/admin/toggleLock/' + this.id,
        function (locked) {
            link.toggleClass('locked', locked === 'true')
        }, 'text'
    ).always(function () {
        link.removeData('busy');
    });
    return false;
});
