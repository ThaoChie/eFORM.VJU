package vn.edu.drl.backend.hibernateDao;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import jakarta.persistence.TypedQuery;
import jakarta.persistence.criteria.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import vn.edu.drl.backend.model.User;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserHibernateDaoTest {

    @Mock
    private EntityManager entityManager;

    private UserHibernateDao dao;

    @BeforeEach
    void setUp() {
        dao = new UserHibernateDao();
        ReflectionTestUtils.setField(dao, "entityManager", entityManager);
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void filterUsers_WithAllAndNullFilters() {
        CriteriaBuilder cb = mock(CriteriaBuilder.class);
        CriteriaQuery<User> cq = mock(CriteriaQuery.class);
        Root<User> root = mock(Root.class);
        Fetch fetch = mock(Fetch.class);
        Path path = mock(Path.class);
        TypedQuery<User> tq = mock(TypedQuery.class);

        when(entityManager.getCriteriaBuilder()).thenReturn(cb);
        when(cb.createQuery(User.class)).thenReturn(cq);
        when(cq.from(User.class)).thenReturn(root);
        when(root.fetch(anyString(), any(JoinType.class))).thenReturn(fetch);
        when(root.get(anyString())).thenReturn(path);
        when(path.get(anyString())).thenReturn(path);
        lenient().when(cb.equal(any(), any(Object.class))).thenReturn(mock(Predicate.class));
        when(entityManager.createQuery(cq)).thenReturn(tq);
        when(tq.getResultList()).thenReturn(List.of(new User()));

        List<User> res1 = dao.filterUsers(1L, 2L, "K2026", "STUDENT");
        assertEquals(1, res1.size());

        List<User> res2 = dao.filterUsers(null, null, "  ", "");
        assertEquals(1, res2.size());
    }

    @Test
    @SuppressWarnings("unchecked")
    void genericCrudAndQueryMethods() {
        User u = new User();
        u.setId(1L);

        assertEquals(u, dao.save(u));
        verify(entityManager).persist(u);

        when(entityManager.merge(u)).thenReturn(u);
        assertEquals(u, dao.update(u));

        when(entityManager.contains(u)).thenReturn(true);
        dao.delete(u);
        verify(entityManager).remove(u);

        when(entityManager.contains(u)).thenReturn(false);
        dao.delete(u);
        verify(entityManager, times(2)).remove(u);

        when(entityManager.find(User.class, 1L)).thenReturn(u);
        assertEquals(Optional.of(u), dao.findById(1L));
        dao.deleteById(1L);

        TypedQuery<User> tq = mock(TypedQuery.class);
        when(entityManager.createQuery(anyString(), eq(User.class))).thenReturn(tq);
        when(tq.getResultList()).thenReturn(List.of(u));
        assertEquals(1, dao.findAll().size());
        assertEquals(1, dao.findByHql("from User where id = :id", Map.of("id", 1L)).size());

        Query nq = mock(Query.class);
        when(entityManager.createNativeQuery(anyString(), eq(User.class))).thenReturn(nq);
        when(nq.getResultList()).thenReturn(List.of(u));
        assertEquals(1, dao.findByNativeQuery("select * from users where id = :id", Map.of("id", 1L)).size());

        Query uq = mock(Query.class);
        when(entityManager.createQuery(anyString())).thenReturn(uq);
        when(uq.executeUpdate()).thenReturn(1);
        assertEquals(1, dao.executeUpdateHql("update User set status = :s", Map.of("s", 1)));

        Query nuq = mock(Query.class);
        when(entityManager.createNativeQuery(anyString())).thenReturn(nuq);
        when(nuq.executeUpdate()).thenReturn(2);
        assertEquals(2, dao.executeNativeUpdate("update users set status = :s", Map.of("s", 1)));
    }
}
