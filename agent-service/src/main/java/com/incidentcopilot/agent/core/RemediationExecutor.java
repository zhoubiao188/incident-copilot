package com.incidentcopilot.agent.core;

import com.incidentcopilot.common.RemediationProposal;

public interface RemediationExecutor {

    String execute(RemediationProposal proposal);
}
