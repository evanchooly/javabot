<table>
    <form action="/admin/addApi" method="POST">
        <tr>
            <td class="top left bare" colspan="4">
                <table class="bare">
                    <tr>
                        <td class="left">${sofia().javadocApiName(.locale_object)}</td>
                        <td><input type="text" name="name"/></td>
                    </tr>
                    <tr>
                        <td class="left">${sofia().mavenGroup(.locale_object)}</td>
                        <td><input type="text" name="groupId"/></td>
                    </tr>
                    <tr>
                        <td class="left">${sofia().mavenArtifact(.locale_object)}</td>
                        <td><input type="text" name="artifactId"/></td>
                    </tr>
                    <tr>
                        <td class="left">${sofia().mavenVersion(.locale_object)}</td>
                        <td><input type="text" name="version"/></td>
                    </tr>
                </table>
            </td>
            <td class="right top">
                <input type="image" src="/assets/images/boomy/add24.png" alt="Add"/>
            </td>
        </tr>
    </form>
    <tr>
        <th>${sofia().javadocApiName(.locale_object)}</th>
        <th>${sofia().mavenGroup(.locale_object)}</th>
        <th>${sofia().mavenArtifact(.locale_object)}</th>
        <th>${sofia().mavenVersion(.locale_object)}</th>
        <th class="right">&nbsp;</th>
    </tr>
    <#list apis() as api>
        <tr>
            <td>${api.name}</td>
            <td>${api.groupId}</td>
            <td>${api.artifactId}</td>
            <td>${api.version}</td>
            <td class="right">
                <form action="/admin/reloadApi/${api.id}" method="POST">
                    <input type="image" src="/assets/images/boomy/refresh24.png" alt="Refresh"/>
                </form>
                <form action="/admin/deleteApi/${api.id}" method="POST">
                    <input type="image" src="/assets/images/boomy/delete24.png" alt="Delete"/>
                </form>
            </td>
        </tr>
    </#list>

</table>
