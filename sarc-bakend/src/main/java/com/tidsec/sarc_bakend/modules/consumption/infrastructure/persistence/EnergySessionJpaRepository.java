package com.tidsec.sarc_bakend.modules.consumption.infrastructure.persistence;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.time.Instant;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.tidsec.sarc_bakend.modules.consumption.domain.model.session.EnergySession;
import com.tidsec.sarc_bakend.modules.consumption.domain.model.session.SessionSource;

interface EnergySessionJpaRepository extends JpaRepository<EnergySession, UUID>, JpaSpecificationExecutor<EnergySession> {

	Optional<EnergySession> findBySourceAndSourceScopeAndExternalSessionId(SessionSource source, String sourceScope,
			String externalSessionId);

	List<EnergySession> findBySourceAndSourceScopeAndExternalSessionIdIn(SessionSource source, String sourceScope,
			Collection<String> externalSessionIds);

	List<EnergySession> findBySourceAndEquipmentIdAndStartedAt(SessionSource source, UUID equipmentId, Instant startedAt);

	@Query(value = """
			select s.* from energy_session s
			where s.state = 'PENDING_LINK' and s.deleted_at is null
			  and (cast(:afterId as uuid) is null or s.id > cast(:afterId as uuid))
			  and not exists (select 1 from energy_physical_review r
			                  where r.session_id = s.id and r.status in ('PENDING','DUPLICATE'))
			order by s.id""", nativeQuery = true)
	List<EnergySession> findPendingLink(@Param("afterId") UUID afterId, Pageable pageable);
}
