<#setting number_format="computer">
<div class="alert alert-error">
<#if hasErrors()>
    <div class="errors">
        <#list errors as error>
            <br/>${error}
        </#list>
    </div>
</#if>
</div>

<form action="/admin/saveConfig" method="POST">
    <table class="form">
        <tr>
            <td class="top">${sofia().configWebUrl(.locale_object)}</td>
            <td class="top right">
                <input type="text" id="url" name="url" value="<#if configuration.url??>${configuration.url}</#if>"/>
            </td>
        </tr>
        <tr>
            <td class="right">
            ${sofia().configIrcServer(.locale_object)}
            </td>
            <td class="right">
                <input type="text" id="server" name="server" value="<#if configuration.server??>${configuration.server}</#if>"/>
            </td>
        </tr>
        <tr>
            <td>
            ${sofia().configIrcPort(.locale_object)}
            </td>
            <td class="right">
                <input type="text" id="port" name="port" value="<#if configuration.port??>${configuration.port}</#if>"/>
            </td>
        </tr>
        <tr>
            <td>
            ${sofia().configIrcHistory(.locale_object)}
            </td>
            <td class="right">
                <input type="text" id="historyLength" name="historyLength"
                       value="<#if configuration.historyLength??>${configuration.historyLength}</#if>"/>
            </td>
        </tr>
        <tr>
            <td>
            ${sofia().configIrcTrigger(.locale_object)}
            </td>
            <td class="right">
                <input type="text" id="trigger" name="trigger" value="<#if configuration.trigger??>${configuration.trigger}</#if>"/>
            </td>
        </tr>
        <tr>
            <td>
            ${sofia().configIrcNick(.locale_object)}
            </td>
            <td class="right">
                <input type="text" id="nick" name="nick" value="<#if configuration.nick??>${configuration.nick}</#if>"/>
            </td>
        </tr>
        <tr>
            <td>
            ${sofia().configIrcPassword(.locale_object)}
            </td>
            <td class="right">
                <input type="password" id="password" name="password" value="<#if configuration.password??>${configuration.password}</#if>"/>
            </td>
        </tr>
        <tr>
            <td>
            ${sofia().configThrottleThreshold(.locale_object)}
            </td>
            <td class="right">
                <input type="text" id="throttleThreshold" name="throttleThreshold"
                       value="<#if configuration.throttleThreshold??>${configuration.throttleThreshold}</#if>"/>
            </td>
        </tr>
        <tr>
            <td>
            ${sofia().configMinimumNickservAge(.locale_object)}
            </td>
            <td class="right">
                <input type="text" id="minimumNickServAge" name="minimumNickServAge"
                       value="<#if configuration.minimumNickServAge??>${configuration.minimumNickServAge}</#if>"/>
            </td>
        </tr>
        <tr>
            <td class="right form-submit" colspan="2">
                <input type="submit" value="Save"/>
            </td>
        </tr>
    </table>
</form>

<h2>Operations:</h2>
<div class="columns">
    <table class="form operations">
    <#list operations() as operation>
        <tr>
            <td class="top">${operation}</td>
            <td class="top button">
                <form id="enable${operation.name}" <#if enabled(operation.name) >class="inactive"<#else>class="active"</#if> action="/admin/enableOperation/${operation.name}" method="POST">
                    <input type="image" src="/assets/images/boomy/add24.png" title="Enable" alt="Enable"/>
                </form>
            </td>
            <td class="top right button">
                <form id="disable${operation.name}" <#if enabled(operation.name) >class="active"<#else>class="inactive"</#if> action="/admin/disableOperation/${operation.name}" method="POST">
                    <input type="image" src="/assets/images/boomy/delete24.png" title="Disable" alt="Disable"/>
                </form>
            </td>
        </tr>
    </#list>
    </table>
</div>

