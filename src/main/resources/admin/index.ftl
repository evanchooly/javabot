<form action="/admin/add" method="POST">
    <table class="form">
        <tr class="topRow">
            <td><label for="irc">${sofia().ircName(.locale_object)}</label></td>
            <td class="right"><input type="text" id="irc" name="ircName" value="<#if editing.ircName?? >${editing.ircName}</#if>"></td>
        </tr>
        <tr class="topRow">
            <td><label for="host">${sofia().hostName(.locale_object)}</label></td>
            <td class="right"><input type="text" id="host" name="hostName" value="<#if editing.hostName?? >${editing.hostName}</#if>"></td>
        </tr>
        <tr>
            <td><label for="userName">${sofia().email(.locale_object)}</label></td>
            <td class="right"><input type="text" id="userName" name="emailAddress" value="<#if editing.emailAddress?? >${editing.emailAddress}</#if>"></td>
        </tr>
        <tr>
            <td colspan="2" class="form-submit right">
                <input type="submit" value="${sofia().submit(.locale_object)}">
            </td>
        </tr>
    </table>
</form>
<table>
    <tr>
        <th class="top">${sofia().ircName(.locale_object)}</th>
        <th class="top">${sofia().hostName(.locale_object)}</th>
        <th class="top">${sofia().email(.locale_object)}</th>
        <th class="top">${sofia().addedBy(.locale_object)}</th>
        <th class="top">${sofia().addedOn(.locale_object)}</th>
        <th class="top right">${sofia().action(.locale_object)}</th>
    </tr>
    <#list admins as admin>
        <tr id="admin${admin_index}">
            <td><#if admin.ircName??>${admin.ircName}</#if></td>
            <td><#if admin.hostName??>${admin.hostName}</#if></td>
            <td><#if admin.emailAddress??>${admin.emailAddress}</#if></td>
            <td><#if admin.addedBy??>${admin.addedBy}</#if></td>
            <td class="right">${format(admin.updated)}</td>
            <td class="right top">
                <br><#if current.botOwner  >
                    <a href="/admin/edit/${admin.id}"> <img src="/assets/images/boomy/edit.png" alt="Edit"/></a>
                </#if>
                <#if !admin.botOwner >
                    <form action="/admin/delete/${admin.id}" method="POST">
                        <input type="image" src="/assets/images/boomy/delete24.png" alt="Delete"/>
                    </form>
                </#if>
            </td>
        </tr>
    </#list>
</table>